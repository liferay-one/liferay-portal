#!/usr/bin/env bash

cd "$(dirname "${BASH_SOURCE[0]}")"

source ../_common.sh

# Create the OAuth2 application a customer's DXP uses to connect to One.
#
# Every DXP since 2025.Q1 ships marketplace-settings-web, whose Connect step runs
# an OAuth2 Authorization Code flow with PKCE against the portal property
# marketplace.url, using the client ID in marketplace.client.id (default
# "marketplace-client-id") and the redirect URI marketplace.url plus
# marketplace.redirect. The DXP is a public client, keeps the refresh token, and
# renews the access token with grant_type=refresh_token, so the application must
# allow both the PKCE and the Refresh Token grants and register, byte for byte,
# the redirect URI a DXP sends, which is marketplace.url plus
# marketplace.redirect. The portal default of marketplace.redirect is
# /web/marketplace/authorize, so a DXP pointed at One also sets
# marketplace.redirect=/authorize unless its environment maps that default path
# to the authorize page.
#
# The oAuthApplicationUserAgent client extension type cannot provide this
# application: it generates a random client ID and grants only PKCE and JWT
# Bearer. Liferay exposes no headless API for OAuth2 application admin, and the
# JSONWS bridge cannot take the grant type enum list the add method needs, so this
# step drives the OAuth2 admin portlet action URLs with an admin session, the
# same way the one-oauth-app skill creates the local-dev application. The step is
# idempotent: when an application with the client ID already exists it is
# updated in place, so the redirect URIs, grants and scopes converge on the
# values below on every bootstrap and env reset.
#
# The Spring Boot client extension accepts the tokens this application issues
# through the external-dxp entry in liferay.oauth.application.external.reference
# .codes, whose client ID is declared in application-default.properties; the
# application therefore needs no external reference code.
#
# The delivery cart API registers no OAuth2 scope aliases and accepts any
# valid token, and the catalog and order delivery APIs are read only for the
# DXP, so only read scopes on them and on the user account are granted.
#
# Overrides (all optional):
# DXP_OAUTH_CLIENT_ID (default marketplace-client-id)
# DXP_OAUTH_REDIRECT_URIS space separated (default: the local hosts below)
# DXP_OAUTH_SCOPE_ALIASES space separated (default: the APIs the DXP calls)

DXP_OAUTH_APPLICATION_NAME="Marketplace DXP Connector"
DXP_OAUTH_CLIENT_ID="${DXP_OAUTH_CLIENT_ID:-marketplace-client-id}"
DXP_OAUTH_REDIRECT_URIS="${DXP_OAUTH_REDIRECT_URIS:-${LIFERAY_URL}/authorize http://${LIFERAY_ONE_VIRTUAL_HOST:-one.localhost}/authorize http://${LIFERAY_ONE_VIRTUAL_HOST:-one.localhost}:8080/authorize}"
DXP_OAUTH_SCOPE_ALIASES="${DXP_OAUTH_SCOPE_ALIASES:-Liferay.Headless.Admin.User.everything.read Liferay.Headless.Commerce.Delivery.Catalog.everything.read Liferay.Headless.Commerce.Delivery.Order.everything.read}"

OAUTH_PORTLET="com_liferay_oauth2_provider_web_internal_portlet_OAuth2AdminPortlet"

# The application list is a search container paged at 20 rows, and 200 is the
# largest page the portal serves, so the lookup by client ID reads that many.
OAUTH_LIST_URL="${LIFERAY_URL}/group/control_panel/manage?p_p_id=${OAUTH_PORTLET}&p_p_lifecycle=0&p_p_state=maximized&_${OAUTH_PORTLET}_delta=200"

function main {
	_log_in || return 1

	# The CSRF token for portlet action URLs is the page's global
	# Liferay.authToken, bound to the authenticated session. It is harvested once
	# and reused for every action POST below.

	local p_auth

	p_auth=$(_curl_session "${OAUTH_LIST_URL}" | _read_auth_token || true)

	if [[ -z ${p_auth} ]]
	then
		echo "Unable to read the CSRF token from the OAuth2 admin page." >&2

		return 1
	fi

	local application_id

	application_id=$(_curl_session "${OAUTH_LIST_URL}" | _read_application_id "${DXP_OAUTH_CLIENT_ID}" || true)

	_save_application "${p_auth}" "${application_id:-0}"

	application_id=$(_curl_session "${OAUTH_LIST_URL}" | _read_application_id "${DXP_OAUTH_CLIENT_ID}" || true)

	if [[ -z ${application_id} ]]
	then
		echo "Unable to find the OAuth2 application with client ID ${DXP_OAUTH_CLIENT_ID} after saving it." >&2

		return 1
	fi

	_assign_scopes "${p_auth}" "${application_id}"

	_verify_authorize_endpoint

	echo "OAuth2 application ${DXP_OAUTH_APPLICATION_NAME} (client ID ${DXP_OAUTH_CLIENT_ID}, id ${application_id}) is ready for DXP connections."
}

function _assign_scopes {
	local p_auth="${1}"
	local application_id="${2}"

	# The assign-scopes page renders every alias the portal knows as a checkbox
	# value, so the requested aliases are checked against it before posting; an
	# alias the portal does not have would otherwise be dropped silently.

	local assign_page_url="${OAUTH_LIST_URL}&_${OAUTH_PORTLET}_mvcRenderCommandName=%2Foauth2_provider%2Fassign_scopes&_${OAUTH_PORTLET}_navigation=assign_scopes&_${OAUTH_PORTLET}_oAuth2ApplicationId=${application_id}"

	# A new virtual instance registers its scope aliases some time after it is
	# created, so wait up to two minutes for every alias to appear.

	local available_scope_aliases
	local elapsed=0
	local missing_scope_alias
	local scope_alias

	while true
	do
		available_scope_aliases=$(_curl_session "${assign_page_url}" | _read_scope_aliases)

		missing_scope_alias=""

		for scope_alias in ${DXP_OAUTH_SCOPE_ALIASES}
		do
			if ! grep --fixed-strings --line-regexp --quiet "${scope_alias}" <<< "${available_scope_aliases}"
			then
				missing_scope_alias="${scope_alias}"

				break
			fi
		done

		if [[ -z ${missing_scope_alias} ]]
		then
			break
		fi

		if [[ ${elapsed} -ge 120 ]]
		then
			echo "Scope alias ${missing_scope_alias} is not available on ${LIFERAY_URL}." >&2

			return 1
		fi

		sleep 5

		elapsed=$((elapsed + 5))
	done

	local scope_arguments=()

	for scope_alias in ${DXP_OAUTH_SCOPE_ALIASES}
	do
		scope_arguments+=(--data-urlencode "_${OAUTH_PORTLET}_scopeAliases=${scope_alias}")
	done

	local assign_action_url="${LIFERAY_URL}/group/control_panel/manage?p_p_id=${OAUTH_PORTLET}&p_p_lifecycle=1&_${OAUTH_PORTLET}_jakarta.portlet.action=%2Foauth2_provider%2Fassign_scopes&p_auth=${p_auth}"

	_curl_session \
		--data-urlencode "_${OAUTH_PORTLET}_oAuth2ApplicationId=${application_id}" \
		"${scope_arguments[@]}" \
		--location \
		--output /dev/null \
		--request POST \
		"${assign_action_url}"

	echo "Assigned scopes to OAuth2 application ${DXP_OAUTH_CLIENT_ID}: ${DXP_OAUTH_SCOPE_ALIASES}."
}

function _read_application_id {
	python3 -c "
import re
import sys

client_id = sys.argv[1]

html = sys.stdin.read()

for match in re.finditer(r'<tr\b[^>]*>(.*?)</tr>', html, re.DOTALL):
	row = match.group(1)

	if not re.search(
			r'lfr-client-id-column[^>]*>\s*' + re.escape(client_id) + r'\s*</td>',
			row):

		continue

	id_match = re.search(r'oAuth2ApplicationId=(\d+)', row)

	if id_match:
		print(id_match.group(1))

		sys.exit(0)

sys.exit(1)
" "${1}"
}

function _read_scope_aliases {
	python3 -c "
import re
import sys

html = sys.stdin.read()

for match in re.finditer(r'name=\"[^\"]*_scopeAliases\"[^>]*value=\"([^\"]+)\"|value=\"([^\"]+)\"[^>]*name=\"[^\"]*_scopeAliases\"', html):
	for alias in (match.group(1) or match.group(2)).split():
		print(alias)
"
}

function _save_application {
	local p_auth="${1}"
	local application_id="${2}"

	# Client profile 5 is Other, the only profile that offers every grant type,
	# and client authentication method none makes the client public: the DXP has
	# no secret to send. Marking the application trusted skips the consent
	# screen inside the 500 px popup the DXP opens.

	local redirect_uris

	redirect_uris=$(printf '%s\n' ${DXP_OAUTH_REDIRECT_URIS})

	local update_action_url="${LIFERAY_URL}/group/control_panel/manage?p_p_id=${OAUTH_PORTLET}&p_p_lifecycle=1&_${OAUTH_PORTLET}_jakarta.portlet.action=%2Foauth2_provider%2Fupdate_oauth2_application&p_auth=${p_auth}"

	_curl_session \
		--data-urlencode "_${OAUTH_PORTLET}_clientAuthenticationMethod=none" \
		--data-urlencode "_${OAUTH_PORTLET}_clientId=${DXP_OAUTH_CLIENT_ID}" \
		--data-urlencode "_${OAUTH_PORTLET}_clientProfile=5" \
		--data-urlencode "_${OAUTH_PORTLET}_grant-AUTHORIZATION_CODE_PKCE=true" \
		--data-urlencode "_${OAUTH_PORTLET}_grant-REFRESH_TOKEN=true" \
		--data-urlencode "_${OAUTH_PORTLET}_homePageURL=${LIFERAY_URL}" \
		--data-urlencode "_${OAUTH_PORTLET}_name=${DXP_OAUTH_APPLICATION_NAME}" \
		--data-urlencode "_${OAUTH_PORTLET}_oAuth2ApplicationId=${application_id}" \
		--data-urlencode "_${OAUTH_PORTLET}_redirectURIs=${redirect_uris}" \
		--data-urlencode "_${OAUTH_PORTLET}_trustedApplication=true" \
		--location \
		--output /dev/null \
		--request POST \
		"${update_action_url}"

	if [[ ${application_id} == "0" ]]
	then
		echo "Created OAuth2 application ${DXP_OAUTH_CLIENT_ID} with redirect URIs: ${DXP_OAUTH_REDIRECT_URIS}."
	else
		echo "Updated OAuth2 application ${DXP_OAUTH_CLIENT_ID} (id ${application_id}) with redirect URIs: ${DXP_OAUTH_REDIRECT_URIS}."
	fi
}

# The authorize endpoint sends every request without a session to the login
# page before it looks at the client ID or the redirect URI, so only a request
# with the admin session proves the registration: the application is trusted,
# so a valid client ID, a registered redirect URI and assigned scopes answer
# with a redirect to that URI carrying an authorization code, and anything
# else answers 400. Every redirect URI is probed with every scope alias; the
# Refresh Token grant is the one setting this probe cannot observe.

function _verify_authorize_endpoint {
	local redirect_uri

	for redirect_uri in ${DXP_OAUTH_REDIRECT_URIS}
	do
		local response

		response=$(_curl_session \
			--data-urlencode "client_id=${DXP_OAUTH_CLIENT_ID}" \
			--data-urlencode "code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM" \
			--data-urlencode "code_challenge_method=S256" \
			--data-urlencode "redirect_uri=${redirect_uri}" \
			--data-urlencode "response_type=code" \
			--data-urlencode "scope=${DXP_OAUTH_SCOPE_ALIASES}" \
			--get \
			--output /dev/null \
			--write-out "%{http_code} %{redirect_url}" \
			"${LIFERAY_URL}/o/oauth2/authorize")

		if [[ ${response} != "30"[23]" ${redirect_uri}?code="* ]]
		then
			echo "The authorize endpoint answered \"${response}\" for client ID ${DXP_OAUTH_CLIENT_ID}, redirect URI ${redirect_uri} and scopes ${DXP_OAUTH_SCOPE_ALIASES}; expected a redirect to that URI with an authorization code." >&2

			return 1
		fi
	done
}

main "${@}"