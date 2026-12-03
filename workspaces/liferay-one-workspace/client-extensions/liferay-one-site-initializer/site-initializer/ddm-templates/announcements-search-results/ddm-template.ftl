<#assign
	datePatterns =
		{
			"es_ES": "d 'de' MMMM 'de' yyyy",
			"ja_JP": "yyyy年M月d日",
			"pt_BR": "d 'de' MMMM 'de' yyyy"
		}
	datePattern = datePatterns[locale?string]!"MMMM d, yyyy"
	searchDocuments = {}
	taxonomyCategoryNames = {}
/>

<#list searchResultsPortletDisplayContext.getDocuments() as document>
	<#assign searchDocuments = searchDocuments + {document.get("entryClassPK"): document} />
</#list>

<#if entries?has_content && entries[0].isAssetCategoriesOrTagsVisible()>
	<#assign
		taxonomyCategoriesURL = "/headless-admin-taxonomy/v1.0/sites/" + themeDisplay.getScopeGroupId()?c + "/taxonomy-categories?fields=id,name&pageSize=100&page="
		taxonomyCategories = restClient.get(taxonomyCategoriesURL + "1")
		taxonomyCategoryItems = taxonomyCategories.items![]
	/>

	<#if (taxonomyCategories.lastPage!1) gt 1>
		<#list 2..taxonomyCategories.lastPage as taxonomyCategoriesPage>
			<#assign taxonomyCategoryItems = taxonomyCategoryItems + restClient.get(taxonomyCategoriesURL + taxonomyCategoriesPage?c).items![] />
		</#list>
	</#if>

	<#list taxonomyCategoryItems as taxonomyCategory>
		<#assign taxonomyCategoryNames = taxonomyCategoryNames + {taxonomyCategory.id: taxonomyCategory.name} />
	</#list>
</#if>

<div class="lo-announcements-results">
	<div class="color-neutral-8 lo-announcements-results-count mb-3 text-right">
		<strong>${searchContainer.getTotal()}</strong> ${languageUtil.get(locale, "announcements")}
	</div>

	<ul class="list-unstyled lo-announcements-list">
		<#if entries?has_content>
			<#list entries as entry>
				<#assign
					entryTaxonomyCategoryNames = []
					searchDocument = searchDocuments[entry.getClassPK()?c]!
				/>

				<#if searchDocument?has_content>
					<#list searchDocument.getValues("assetCategoryIds") as assetCategoryId>
						<#if taxonomyCategoryNames[assetCategoryId]??>
							<#assign entryTaxonomyCategoryNames = entryTaxonomyCategoryNames + [taxonomyCategoryNames[assetCategoryId]] />
						</#if>
					</#list>
				</#if>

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
							<#if entry.isCreationDateVisible() && searchDocument?has_content && searchDocument.get("displayDate")?has_content>
								<span class="lo-announcement-card-date">
									${dateUtil.getDate(searchDocument.getDate("displayDate"), datePattern, locale, timeZone)}
								</span>
							</#if>

							<#if entryTaxonomyCategoryNames?has_content>
								<span class="d-inline-flex flex-wrap lo-badge">
									<#list entryTaxonomyCategoryNames as entryTaxonomyCategoryName>
										<span class="product-tag px-2 py-1 rounded text-nowrap">${entryTaxonomyCategoryName}</span>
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