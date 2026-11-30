<#assign
	datePatterns =
		{
			"es_ES": "d 'de' MMMM 'de' yyyy",
			"ja_JP": "yyyy年M月d日",
			"pt_BR": "d 'de' MMMM 'de' yyyy"
		}
	datePattern = datePatterns[locale?string]!"MMMM d, yyyy"
/>

<div class="lo-announcements-results">
	<div class="color-neutral-8 lo-announcements-results-count mb-3 text-right">
		<strong>${searchContainer.getTotal()}</strong> ${languageUtil.get(locale, "announcements")}
	</div>

	<ul class="list-unstyled lo-announcements-list">
		<#if entries?has_content>
			<#list entries as entry>
				<#assign
					structuredContent = restClient.get("/headless-delivery/v1.0/structured-contents/" + entry.getClassPK()?c + "?fields=datePublished,taxonomyCategoryBriefs")
				/>

				<li>
					<a class="d-block lo-announcement-card mb-3 one-card p-4 text-decoration-none" href="${entry.getViewURL()}">
						<h5 class="color-neutral-10 font-weight-semi-bold lo-announcement-card-title mb-2">
							${entry.getHighlightedTitle()}
						</h5>

						<#if entry.isContentVisible()>
							<p class="lo-announcement-card-content mb-3">
								${entry.getContent()}
							</p>
						</#if>

						<div class="align-items-center d-flex flex-wrap lo-announcement-card-meta">
							<#if structuredContent.datePublished?has_content>
								<span class="lo-announcement-card-date">
									${dateUtil.getDate(structuredContent.datePublished?datetime.iso, datePattern, locale, timeZone)}
								</span>
							</#if>

							<#if entry.isAssetCategoriesOrTagsVisible() && structuredContent.taxonomyCategoryBriefs?has_content>
								<span class="d-inline-flex flex-wrap lo-badge">
									<#list structuredContent.taxonomyCategoryBriefs as taxonomyCategoryBrief>
										<span class="product-tag px-2 py-1 rounded text-nowrap">${taxonomyCategoryBrief.taxonomyCategoryName}</span>
									</#list>
								</span>
							</#if>
						</div>
					</a>
				</li>
			</#list>
		</#if>
	</ul>
</div>