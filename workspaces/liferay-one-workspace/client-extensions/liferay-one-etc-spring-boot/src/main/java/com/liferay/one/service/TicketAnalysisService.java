/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.jira.service.KnownIssueService;
import com.liferay.one.model.AgentCallResult;
import com.liferay.one.model.AnalysisRun;
import com.liferay.one.model.TicketAnalysisInput;
import com.liferay.one.model.TicketAnalysisResult;
import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.util.KnownIssueUtil;
import com.liferay.one.util.PlaceholderUtil;
import com.liferay.one.util.TriageParser;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.net.URI;
import java.net.URISyntaxException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.PreDestroy;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/**
 * @author Ibai Ruiz
 */
@Service
public class TicketAnalysisService {

	public static String getRequestText(
		String offeringName, TicketAnalysisInput ticketAnalysisInput) {

		List<String> knownValues = new ArrayList<>();

		if (Validator.isNotNull(offeringName)) {
			knownValues.add("Offering: " + offeringName);
		}

		String deployment = StringUtil.trim(
			ticketAnalysisInput.getDeployment());

		if (!deployment.isEmpty() &&
			!StringUtil.equalsIgnoreCase(deployment, "unknown")) {

			knownValues.add("Deployment: " + deployment);
		}

		String version = StringUtil.trim(ticketAnalysisInput.getVersion());

		if (!version.isEmpty()) {
			knownValues.add("Liferay version: " + version);
		}

		String environment = StringUtil.trim(
			ticketAnalysisInput.getEnvironment());

		if (!environment.isEmpty()) {
			knownValues.add("Environment: " + environment);
		}

		String language = StringUtil.trim(ticketAnalysisInput.getLanguage());

		if (!language.isEmpty()) {
			knownValues.add("Language: " + language);
		}

		String description = StringUtil.trim(
			ticketAnalysisInput.getDescription());

		if (knownValues.isEmpty()) {
			return description;
		}

		return StringBundler.concat(
			description, "\n\n(From the support form: ",
			StringUtil.merge(knownValues, "; "), ".)");
	}

	public static List<TicketAnalysisResult.Source> getSources(
		String markdown) {

		if (Validator.isNull(markdown)) {
			return new ArrayList<>();
		}

		Map<String, TicketAnalysisResult.Source> sources =
			new LinkedHashMap<>();

		Matcher matcher = _linkPattern.matcher(markdown);

		while (matcher.find() && (sources.size() < 5)) {
			String url = matcher.group(2);

			if (sources.containsKey(url) || !_isLiferayURL(url)) {
				continue;
			}

			String title = StringUtil.trim(matcher.group(1));

			if (title.isEmpty()) {
				title = url;
			}

			sources.put(url, new TicketAnalysisResult.Source(title, url));
		}

		return new ArrayList<>(sources.values());
	}

	public static List<String> splitQuestions(String text) {
		List<String> questions = new ArrayList<>();

		if (Validator.isNull(text)) {
			return questions;
		}

		for (String line : text.split("\n")) {
			String trimmedLine = StringUtil.trim(line);

			if (trimmedLine.isEmpty()) {
				continue;
			}

			Matcher markerMatcher = _listMarkerPattern.matcher(trimmedLine);

			if (markerMatcher.find()) {
				String question = _clean(
					trimmedLine.substring(markerMatcher.end()));

				if (!question.isEmpty()) {
					questions.add(question);
				}

				continue;
			}

			String[] sentences = _sentenceBoundaryPattern.split(trimmedLine);

			for (String sentence : sentences) {
				String question = _clean(sentence);

				if (!question.endsWith("?")) {
					continue;
				}

				questions.add(question);
			}
		}

		if (questions.isEmpty()) {
			String question = _clean(text);

			if (!question.isEmpty()) {
				questions.add(question);
			}
		}

		if (questions.size() > _MAX_QUESTIONS) {
			return new ArrayList<>(questions.subList(0, _MAX_QUESTIONS));
		}

		return questions;
	}

	public void analyze(
		AnalysisRun analysisRun, Jwt jwt,
		TicketAnalysisInput ticketAnalysisInput) {

		if (analysisRun.isStopped()) {
			return;
		}

		TicketAnalysisResult ticketAnalysisResult;

		try {
			ticketAnalysisResult = _getResult(
				analysisRun, jwt, ticketAnalysisInput);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to analyze the ticket request of run " +
					analysisRun.getRunId(),
				exception);

			ticketAnalysisResult = TicketAnalysisResult.unavailable(
				AgentCallResult.ERROR_CODE_SERVER);
		}

		analysisRun.complete(ticketAnalysisResult);
	}

	@PreDestroy
	public void destroy() {
		_executorService.shutdownNow();
	}

	public AnalysisRun getAnalysisRun(String runId, String userKey) {
		return _analysisRunStore.get(runId, userKey);
	}

	public boolean onKnownIssueSearch(String userKey) {
		AnalysisRun analysisRun = _analysisRunStore.getByUser(userKey);

		if (analysisRun == null) {
			return false;
		}

		analysisRun.advanceStage(AnalysisRun.STAGE_LOOKING_FOR_KNOWN_ISSUES);

		return true;
	}

	public boolean onMatches(List<String> keys, String userKey) {
		AnalysisRun analysisRun = _analysisRunStore.getByUser(userKey);

		if (analysisRun == null) {
			return false;
		}

		List<String> matchKeys = new ArrayList<>();

		if (keys != null) {
			for (String key : keys) {
				if (Validator.isNull(key) || (matchKeys.size() >= 20)) {
					continue;
				}

				matchKeys.add(StringUtil.trim(key));
			}
		}

		analysisRun.setMatchKeys(matchKeys);

		analysisRun.advanceStage(AnalysisRun.STAGE_PREPARING_TICKET);

		return true;
	}

	public boolean onTriage(String triage, String userKey) {
		AnalysisRun analysisRun = _analysisRunStore.getByUser(userKey);

		if (analysisRun == null) {
			return false;
		}

		if (triage == null) {
			triage = StringPool.BLANK;
		}

		analysisRun.setTriage(triage);

		analysisRun.advanceStage(AnalysisRun.STAGE_PREPARING_TICKET);

		return true;
	}

	public AnalysisRun start(
		Jwt jwt, TicketAnalysisInput ticketAnalysisInput, String userKey) {

		AnalysisRun analysisRun = _analysisRunStore.start(userKey);

		try {
			_executorService.execute(
				() -> analyze(analysisRun, jwt, ticketAnalysisInput));
		}
		catch (RejectedExecutionException rejectedExecutionException) {
			if (_log.isDebugEnabled()) {
				_log.debug(
					"Unable to run the analysis, no thread is left",
					rejectedExecutionException);
			}

			analysisRun.complete(
				TicketAnalysisResult.unavailable(
					AgentCallResult.ERROR_CODE_RATE_LIMITED));
		}

		return analysisRun;
	}

	public boolean stop(String runId, String userKey) {
		return _analysisRunStore.stop(runId, userKey);
	}

	private static String _clean(String text) {
		Matcher matcher = _whitespacePattern.matcher(text);

		String question = matcher.replaceAll(StringPool.SPACE);

		Matcher decorationMatcher = _decorationPattern.matcher(question);

		question = decorationMatcher.replaceAll(StringPool.BLANK);

		if (question.length() > _MAX_QUESTION_LENGTH) {
			String cut = StringUtil.trimTrailing(
				question.substring(0, _MAX_QUESTION_LENGTH - 1));

			question = cut + "\u2026";
		}

		return question;
	}

	private static boolean _isLiferayURL(String url) {
		try {
			URI uri = new URI(url);

			String host = uri.getHost();

			if ((host == null) || !Objects.equals(uri.getScheme(), "https")) {
				return false;
			}

			host = StringUtil.toLowerCase(host, Locale.ROOT);

			if (host.equals("liferay.com") || host.endsWith(".liferay.com")) {
				return true;
			}

			return false;
		}
		catch (URISyntaxException uriSyntaxException) {
			if (_log.isDebugEnabled()) {
				_log.debug("Unable to parse a source URL", uriSyntaxException);
			}

			return false;
		}
	}

	private String _getComponentKey(
		TicketOfferingOption ticketOfferingOption, Map<String, String> triage) {

		if (ticketOfferingOption == null) {
			return StringPool.BLANK;
		}

		List<String> componentOptions = TransformUtil.transform(
			ticketOfferingOption.getComponents(), TicketOption::getName);

		String componentName = TriageParser.getComponent(
			componentOptions, triage);

		return _getOptionKey(
			componentName, ticketOfferingOption.getComponents());
	}

	private TicketAnalysisResult.KnownIssue _getKnownIssue(
		List<String> keys, String version) {

		List<JSONObject> eventJSONObjects;

		try {
			eventJSONObjects = _knownIssueService.getKnownIssueEvents(
				keys, version);
		}
		catch (Exception exception) {
			Class<?> exceptionClass = exception.getClass();

			_log.warn(
				StringBundler.concat(
					"Unable to read the known issues of an analysis: ",
					exceptionClass.getSimpleName()));

			return null;
		}

		for (JSONObject eventJSONObject : eventJSONObjects) {
			JSONObject bugJSONObject = eventJSONObject.optJSONObject("bug");

			if (bugJSONObject == null) {
				continue;
			}

			String key = bugJSONObject.optString("key", StringPool.BLANK);

			if (!KnownIssueUtil.isPublicKey(key)) {
				continue;
			}

			return new TicketAnalysisResult.KnownIssue(
				bugJSONObject.optString("fixStatus", "none"),
				bugJSONObject.optString("fixVersion", StringPool.BLANK),
				bugJSONObject.optString("alreadyIn", StringPool.BLANK), key,
				bugJSONObject.optString("summary", StringPool.BLANK),
				bugJSONObject.optString("title", StringPool.BLANK),
				bugJSONObject.optString("url", StringPool.BLANK));
		}

		return null;
	}

	private String _getOptionKey(
		String name, List<TicketOption> ticketOptions) {

		if (Validator.isNull(name)) {
			return StringPool.BLANK;
		}

		for (TicketOption ticketOption : ticketOptions) {
			if (StringUtil.equalsIgnoreCase(
					ticketOption.getName(), StringUtil.trim(name))) {

				return ticketOption.getKey();
			}
		}

		return StringPool.BLANK;
	}

	private TicketAnalysisResult _getResult(
		AnalysisRun analysisRun, Jwt jwt,
		TicketAnalysisInput ticketAnalysisInput) {

		TicketOptions ticketOptions = _getTicketOptions();

		TicketOfferingOption ticketOfferingOption = _getTicketOfferingOption(
			ticketAnalysisInput.getOfferingKey(), ticketOptions);

		String offeringName = StringPool.BLANK;

		if (ticketOfferingOption != null) {
			offeringName = ticketOfferingOption.getName();
		}

		Map<String, String> context = new LinkedHashMap<>();

		context.put(
			"aiHubChatInstanceExternalReferenceCode", analysisRun.getRunId());
		context.put(
			"request",
			PlaceholderUtil.withoutPlaceholders(
				getRequestText(offeringName, ticketAnalysisInput)));

		AgentCallResult agentCallResult = _aiHubCellService.runAgent(
			context, jwt);

		if (agentCallResult.isUnavailable()) {
			return TicketAnalysisResult.unavailable(
				agentCallResult.getErrorCode());
		}

		String output = StringUtil.trim(agentCallResult.getOutput());
		String triageText = analysisRun.getTriage();

		if (Validator.isNull(triageText)) {
			List<String> questions = splitQuestions(output);

			if (questions.isEmpty()) {
				return TicketAnalysisResult.unavailable(
					AgentCallResult.ERROR_CODE_SERVER);
			}

			return TicketAnalysisResult.needsDetails(questions);
		}

		Map<String, String> triage = TriageParser.parse(triageText);

		TicketAnalysisResult.KnownIssue knownIssue = null;

		List<String> matchKeys = analysisRun.getMatchKeys();

		if (!matchKeys.isEmpty()) {
			knownIssue = _getKnownIssue(
				matchKeys, ticketAnalysisInput.getVersion());
		}

		TicketAnalysisResult.Answer answer = null;

		if (knownIssue == null) {
			String exitReason = TriageParser.getExitReason(triage);

			if (!exitReason.isEmpty()) {
				return TicketAnalysisResult.needsEngineer(
					_toReason(exitReason));
			}

			if (TriageParser.isHowToQuestion(triage) && !output.isEmpty()) {
				answer = new TicketAnalysisResult.Answer(
					getSources(output), output);
			}
		}

		return TicketAnalysisResult.suggested(
			answer, knownIssue,
			new TicketAnalysisResult.Suggestion(
				_getComponentKey(ticketOfferingOption, triage),
				KnownIssueUtil.getFirstSentence(
					ticketAnalysisInput.getDescription()),
				_getSystemStatusKey(ticketOptions, triage)));
	}

	private String _getSystemStatusKey(
		TicketOptions ticketOptions, Map<String, String> triage) {

		if (ticketOptions == null) {
			return StringPool.BLANK;
		}

		return _getOptionKey(
			triage.get("systemStatus"), ticketOptions.getSystemStatuses());
	}

	private TicketOfferingOption _getTicketOfferingOption(
		String offeringKey, TicketOptions ticketOptions) {

		if (ticketOptions == null) {
			return null;
		}

		for (TicketOfferingOption ticketOfferingOption :
				ticketOptions.getOfferings()) {

			if (StringUtil.equalsIgnoreCase(
					ticketOfferingOption.getKey(), offeringKey)) {

				return ticketOfferingOption;
			}
		}

		return null;
	}

	private TicketOptions _getTicketOptions() {
		try {
			return _ticketWizardOptionsService.getTicketOptions();
		}
		catch (Exception exception) {
			Class<?> exceptionClass = exception.getClass();

			_log.warn(
				StringBundler.concat(
					"Unable to read the ticket options for an analysis: ",
					exceptionClass.getSimpleName()));

			return null;
		}
	}

	private String _toReason(String exitReason) {
		if (exitReason.equals(TriageParser.EXIT_REASON_CRITICAL)) {
			return TicketAnalysisResult.REASON_CRITICAL;
		}

		if (exitReason.equals(TriageParser.EXIT_REASON_LIFERAY_ACTION)) {
			return TicketAnalysisResult.REASON_LIFERAY_ACTION;
		}

		return TicketAnalysisResult.REASON_HUMAN_REQUESTED;
	}

	private static final int _MAX_QUESTION_LENGTH = 500;

	private static final int _MAX_QUESTIONS = 3;

	private static final Log _log = LogFactory.getLog(
		TicketAnalysisService.class);

	private static final Pattern _decorationPattern = Pattern.compile(
		"^[*_`\\s]+|[*_`\\s]+\\z");
	private static final Pattern _linkPattern = Pattern.compile(
		"\\[([^\\]\\n]{0,200})\\]\\((https://[^)\\s]{1,500})\\)");
	private static final Pattern _listMarkerPattern = Pattern.compile(
		"^(\\d{1,2}[.)]|[-*\u2022])\\s+");
	private static final Pattern _sentenceBoundaryPattern = Pattern.compile(
		"(?<=[.!?])\\s+");
	private static final Pattern _whitespacePattern = Pattern.compile(
		"\\s+", Pattern.UNICODE_CHARACTER_CLASS);

	@Autowired
	private AIHubCellService _aiHubCellService;

	@Autowired
	private AnalysisRunStore _analysisRunStore;

	private final ExecutorService _executorService = new ThreadPoolExecutor(
		0, 20, 60, TimeUnit.SECONDS, new SynchronousQueue<>(),
		runnable -> {
			Thread thread = new Thread(runnable, "Ticket Wizard Analysis");

			thread.setDaemon(true);

			return thread;
		});

	@Autowired
	private KnownIssueService _knownIssueService;

	@Autowired
	private TicketWizardOptionsService _ticketWizardOptionsService;

}