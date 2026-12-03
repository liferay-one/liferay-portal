/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

/**
 * Joins the files that describe a consumable product into one row for each
 * metric. The usage report generator reads the same join at run time: a
 * usage definition, the entitlement definitions linked to it, the SKUs that
 * grant each definition, and the consumption role of each SKU.
 *
 * Each check below is a rule of UsageReportGenerator, UsageAllotment, or
 * the product import. The generator applies most of them with a log line
 * and a skipped project, so the check is the only place that fails.
 */

import * as fs from 'fs';
import * as path from 'path';

import {
	BATCH_DIR,
	SPRING_BOOT_DIR,
	WORKSPACE_ROOT,
	listFiles,
	readJSON,
	relative,
} from '../lib.ts';

import type {IExtraction} from '../lib.ts';

interface ICatalog {
	entitlementDefinitionSkusFile: string;
	entitlementDefinitionsFile: string;
	productsFile: string;
	usageDefinitionsFile: string;
}

interface IDefinition {
	erc: string;
	file: string;
	grantType: null | string;
	metric: string;
	name: string;
	overageRate: null | number;
	overageSku: null | string;
	overageSkuLabel: null | string;
	quantity: null | number;
	skus: ISku[];
	unit: null | string;
}

interface IGap {
	detail: string;
	metric: null | string;
	severity: 'high' | 'info' | 'low' | 'medium';
	source: string;
	title: string;
}

interface IMetric {
	bucketSize: null | number;
	definitions: IDefinition[];
	erc: string;
	file: string;
	notes: string[];
	period: null | string;
	status: 'broken' | 'ok' | 'unreported';
	unit: null | string;
	unlinked: IDefinition[];
	usageSource: null | string;
	usageSourceMetricKey: null | string;
	usageSourceUnit: null | string;
}

interface ISku {
	declared: boolean;
	erc: string;
	file: null | string;
	label: string;
	productERC: null | string;
	productName: null | string;
	role: null | string;
}

const OPTION_KEY = 'consumption-role';

const ROLE_ADD_ON = 'add-on';

const ROLE_ALLOTMENT = 'allotment';

const ROLE_OVERAGE = 'overage';

const ROLES = [ROLE_ADD_ON, ROLE_ALLOTMENT, ROLE_OVERAGE];

const PRODUCT_BATCH_DIR = path.join(
	WORKSPACE_ROOT,
	'client-extensions/liferay-one-batch-products/batch'
);

const SEED_DIR = path.join(WORKSPACE_ROOT, 'scripts/seed/data');

const CATALOGS: ICatalog[] = [
	{
		entitlementDefinitionSkusFile: path.join(
			PRODUCT_BATCH_DIR,
			'02-entitlement-definition-sku.batch-engine-data.json'
		),
		entitlementDefinitionsFile: path.join(
			PRODUCT_BATCH_DIR,
			'01-entitlement-definition.batch-engine-data.json'
		),
		productsFile: path.join(
			PRODUCT_BATCH_DIR,
			'05-commerce-product.batch-engine-data.json'
		),
		usageDefinitionsFile: path.join(
			PRODUCT_BATCH_DIR,
			'00-usage-definition.batch-engine-data.json'
		),
	},
	{
		entitlementDefinitionSkusFile: path.join(
			SEED_DIR,
			'17-entitlement-definition-sku.batch-engine-data.json'
		),
		entitlementDefinitionsFile: path.join(
			SEED_DIR,
			'15-entitlement-definition.batch-engine-data.json'
		),
		productsFile: path.join(
			SEED_DIR,
			'06-commerce-product.batch-engine-data.json'
		),
		usageDefinitionsFile: path.join(
			SEED_DIR,
			'13-usage-definition.batch-engine-data.json'
		),
	},
];

const OPTION_FILE = path.join(
	BATCH_DIR,
	'09-commerce-option.batch-engine-data.json'
);

const USAGE_SOURCE_DIR = path.join(
	SPRING_BOOT_DIR,
	'src/main/java/com/liferay/one/usage'
);

/**
 * The units that UsageUnitUtil converts. A quantity converts between two of
 * them, or between two units that are both outside this list. A missing unit
 * converts only to another missing unit or to a unit outside this list. Any
 * other pair throws.
 */
const BYTE_UNITS = new Set(['bytes', 'gb', 'gib', 'tb', 'tib']);

export function extract(): IExtraction {
	const actions: NonNullable<IExtraction['actions']> = [];
	const gaps: IGap[] = [];
	const problems: string[] = [];

	// A gap is a place where the files are valid and the model is not
	// complete. It does not fail the check. It shows on the page and as an
	// action.

	const gap = (item: IGap) => {
		gaps.push(item);

		actions.push({
			anchor: 'consumables-gaps',
			detail: item.detail,
			item: item.metric ?? undefined,
			severity: item.severity,
			source: item.source,
			title: item.title,
		});
	};

	const rolelessSkus: ISku[] = [];
	const skus = new Map<string, ISku>();

	for (const catalog of CATALOGS) {
		for (const product of _items(catalog.productsFile)) {
			const option = (product.productOptions ?? []).find(
				(productOption: any) => productOption.key === OPTION_KEY
			);

			const declaredRoles = new Set<string>(
				(option?.productOptionValues ?? []).map(
					(value: any) => value.key
				)
			);

			const selectedRoles = new Set<string>(
				(product.skus ?? []).flatMap((sku: any) =>
					(sku.skuOptions ?? [])
						.filter(
							(skuOption: any) => skuOption.key === OPTION_KEY
						)
						.map((skuOption: any) => skuOption.value)
				)
			);

			for (const role of [...declaredRoles].sort()) {
				if (!selectedRoles.has(role)) {
					gap({
						detail: `${product.name?.en_US ?? product.externalReferenceCode} in ${relative(catalog.productsFile)} declares the ${OPTION_KEY} "${role}", and none of its SKUs selects it.`,
						metric: null,
						severity: 'low',
						source: relative(catalog.productsFile),
						title: `${product.name?.en_US ?? product.externalReferenceCode} declares "${role}" and no SKU uses it`,
					});
				}
			}

			for (const sku of product.skus ?? []) {
				const erc = sku.externalReferenceCode ?? sku.sku;

				const role =
					(sku.skuOptions ?? []).find(
						(skuOption: any) => skuOption.key === OPTION_KEY
					)?.value ?? null;

				const existingSku = skus.get(erc);

				if (existingSku) {
					problems.push(
						`The SKU ${erc} is in both ${existingSku.file} and ${relative(catalog.productsFile)}, so the second file replaces the first.`
					);
				}

				skus.set(erc, {
					declared: !role || declaredRoles.has(role),
					erc,
					file: relative(catalog.productsFile),
					label: _getSkuLabel(product, sku),
					productERC: product.externalReferenceCode,
					productName: product.name?.en_US ?? null,
					role,
				});

				if (option && !role) {
					rolelessSkus.push(skus.get(erc)!);
				}
			}
		}
	}

	const metrics = new Map<string, IMetric>();
	const unlinkedDefinitions: IDefinition[] = [];

	for (const catalog of CATALOGS) {
		for (const usageDefinition of _items(catalog.usageDefinitionsFile)) {
			const existingMetric = metrics.get(
				usageDefinition.externalReferenceCode
			);

			if (existingMetric) {
				problems.push(
					`The usage definition ${usageDefinition.externalReferenceCode} is in both ${existingMetric.file} and ${relative(catalog.usageDefinitionsFile)}, so the second file replaces the first.`
				);
			}

			metrics.set(usageDefinition.externalReferenceCode, {
				bucketSize: usageDefinition.overageBucketSize ?? null,
				definitions: [],
				erc: usageDefinition.externalReferenceCode,
				file: relative(catalog.usageDefinitionsFile),
				notes: [],
				period: usageDefinition.period ?? null,
				status: 'ok',
				unit: usageDefinition.unit ?? null,
				unlinked: [],
				usageSource: usageDefinition.usageSource ?? null,
				usageSourceMetricKey:
					usageDefinition.usageSourceMetricKey ?? null,
				usageSourceUnit: usageDefinition.usageSourceUnit ?? null,
			});
		}
	}

	for (const catalog of CATALOGS) {
		const skuERCsByDefinition = new Map<string, string[]>();

		for (const link of _items(catalog.entitlementDefinitionSkusFile)) {
			const definitionERC =
				link.r_entitlementDefinitionToSku_c_entitlementDefinitionERC;

			if (!skuERCsByDefinition.has(definitionERC)) {
				skuERCsByDefinition.set(definitionERC, []);
			}

			skuERCsByDefinition
				.get(definitionERC)!
				.push(link.skuExternalReferenceCode);
		}

		for (const definition of _items(catalog.entitlementDefinitionsFile)) {
			const metricERC =
				definition.r_usageDefinitionToEntitlementDefinition_c_usageDefinitionERC;

			const file = relative(catalog.entitlementDefinitionsFile);

			if (!metricERC) {
				if (definition.name && definition.defaultQuantity) {
					unlinkedDefinitions.push({
						erc: definition.externalReferenceCode,
						file,
						grantType: definition.grantType ?? null,
						metric: '',
						name: definition.name,
						overageRate: null,
						overageSku: null,
						overageSkuLabel: null,
						quantity: definition.defaultQuantity,
						skus: (
							skuERCsByDefinition.get(
								definition.externalReferenceCode
							) ?? []
						)
							.sort()
							.flatMap((erc) => skus.get(erc) ?? []),
						unit: definition.unit ?? null,
					});
				}

				continue;
			}

			const metric = metrics.get(metricERC);

			if (!metric) {
				problems.push(
					`Entitlement definition ${definition.externalReferenceCode} in ${file} links to the usage definition ${metricERC}, which no usage definition file defines.`
				);

				continue;
			}

			const overageSku =
				definition.overageSkuExternalReferenceCode ?? null;

			metric.definitions.push({
				erc: definition.externalReferenceCode,
				file,
				grantType: definition.grantType ?? null,
				metric: metricERC,
				name: definition.displayName ?? definition.name,
				overageRate: definition.overageRate ?? null,
				overageSku,
				overageSkuLabel: overageSku
					? skus.get(overageSku)?.label ?? null
					: null,
				quantity: definition.defaultQuantity ?? null,
				skus: (
					skuERCsByDefinition.get(definition.externalReferenceCode) ??
					[]
				)
					.sort()
					.map(
						(erc) =>
							skus.get(erc) ?? {
								declared: true,
								erc,
								file: null,
								label: erc,
								productERC: null,
								productName: null,
								role: null,
							}
					),
				unit: definition.unit ?? null,
			});
		}
	}

	const optionRoles = new Set<string>(
		(
			_items(OPTION_FILE).find((option) => option.key === OPTION_KEY)
				?.optionValues ?? []
		).map((value: any) => value.key)
	);

	for (const role of ROLES) {
		if (!optionRoles.has(role)) {
			problems.push(
				`The ${OPTION_KEY} option in ${relative(OPTION_FILE)} has no "${role}" value, so the product import drops that role from every SKU.`
			);
		}
	}

	const usageSourceKeys = _getUsageSourceKeys();

	for (const metric of metrics.values()) {
		metric.definitions.sort((a, b) => a.erc.localeCompare(b.erc));

		const note = (problem: string) => {
			metric.notes.push(problem);

			problems.push(problem);
		};

		if (!metric.usageSource) {
			metric.status = 'unreported';

			const grantCount = metric.definitions.filter(
				(definition) => definition.skus.length
			).length;

			if (grantCount) {
				gap({
					detail: `${grantCount} entitlement definitions that a SKU grants link to ${metric.erc} in ${metric.file}, and the usage definition has no usage source. The generator makes no report for it, so usage over these quantities is not billed.`,
					metric: metric.erc,
					severity: 'info',
					source: metric.file,
					title: `${metric.erc} has quantities and no usage source`,
				});
			}

			for (const definition of metric.definitions) {
				if (definition.overageSku) {
					note(
						`Entitlement definition ${definition.erc} in ${definition.file} names the overage SKU ${definition.overageSku} and links to ${metric.erc}, which has no usage source. The generator makes no report for a usage definition without a source.`
					);
				}
			}

			if (metric.notes.length) {
				metric.status = 'broken';
			}

			continue;
		}

		if (metric.file.startsWith(relative(SEED_DIR))) {
			gap({
				detail: `${metric.erc} has the usage source "${metric.usageSource}" and only ${metric.file} defines it. The product batch does not, so another loader must write the usage definition, its entitlement definitions, and the roles of its SKUs to each environment.`,
				metric: metric.erc,
				severity: 'medium',
				source: metric.file,
				title: `Only the local seed defines ${metric.erc}`,
			});
		}

		if (!usageSourceKeys.has(metric.usageSource)) {
			note(
				`Usage definition ${metric.erc} in ${metric.file} names the usage source "${metric.usageSource}", which no UsageSource class in ${relative(USAGE_SOURCE_DIR)} has as its key.`
			);
		}

		if (
			metric.usageSourceUnit &&
			!_isConvertible(metric.usageSourceUnit, metric.unit)
		) {
			note(
				`Usage definition ${metric.erc} in ${metric.file} reads "${metric.usageSourceUnit}" and reports "${metric.unit}". UsageUnitUtil cannot convert between them.`
			);
		}

		let addOn = false;
		let allotment = false;

		const overagePricings = new Set<string>();

		for (const definition of metric.definitions) {
			if (definition.overageRate !== null && !definition.overageSku) {
				note(
					`Entitlement definition ${definition.erc} in ${definition.file} has an overage rate and no overage SKU. The generator refuses a rate without a SKU.`
				);
			}

			let definitionAllotment = false;

			for (const sku of definition.skus) {
				if (!sku.file) {
					note(
						`SKU ${sku.erc} grants ${definition.erc} for ${metric.erc}, and no product file defines the SKU. The generator skips every project that holds it.`
					);

					continue;
				}

				if (!sku.role) {
					note(
						`SKU ${sku.erc} of ${sku.productName} in ${sku.file} grants ${definition.erc} for ${metric.erc} and has no ${OPTION_KEY} option. The generator skips every project that holds it.`
					);

					continue;
				}

				if (!ROLES.includes(sku.role)) {
					note(
						`SKU ${sku.erc} of ${sku.productName} in ${sku.file} has the ${OPTION_KEY} "${sku.role}". The generator ignores every role other than ${ROLES.join(', ')}.`
					);
				}

				if (!sku.declared) {
					note(
						`SKU ${sku.erc} in ${sku.file} has the ${OPTION_KEY} "${sku.role}", and its product ${sku.productName} does not declare that value in productOptions. The product import drops the role.`
					);
				}

				addOn ||= sku.role === ROLE_ADD_ON;
				definitionAllotment ||= sku.role === ROLE_ALLOTMENT;
			}

			allotment ||= definitionAllotment;

			if (!definitionAllotment) {
				continue;
			}

			if (
				definition.unit &&
				!_isConvertible(definition.unit, metric.unit)
			) {
				note(
					`Entitlement definition ${definition.erc} in ${definition.file} is an allotment with the unit "${definition.unit}", and ${metric.erc} has the unit "${metric.unit}". UsageUnitUtil cannot convert between them.`
				);
			}

			overagePricings.add(
				`${definition.overageSku}|${definition.overageRate}`
			);

			if (!definition.overageSku) {
				gap({
					detail: `${definition.erc} in ${definition.file} is an allotment of ${metric.erc} and names no overage SKU. A report over the allotment then has no SKU, no bucket count, and no amount, and a reviewer must add them.`,
					metric: metric.erc,
					severity: 'medium',
					source: definition.file,
					title: `${definition.erc} has no overage SKU`,
				});

				continue;
			}

			if (!metric.bucketSize) {
				gap({
					detail: `${definition.erc} in ${definition.file} names the overage SKU ${definition.overageSku}, and ${metric.erc} in ${metric.file} has no overageBucketSize. The generator cannot price an overage without a bucket size.`,
					metric: metric.erc,
					severity: 'high',
					source: metric.file,
					title: `${metric.erc} has an overage SKU and no bucket size`,
				});
			}

			if (definition.overageRate === null) {
				gap({
					detail: `${definition.erc} in ${definition.file} names the overage SKU ${definition.overageSku} and no overageRate. A report over the allotment then has a bucket count and no amount.`,
					metric: metric.erc,
					severity: 'low',
					source: definition.file,
					title: `${definition.erc} has no overage rate`,
				});
			}

			const overageSku = skus.get(definition.overageSku);

			if (!overageSku) {
				note(
					`Entitlement definition ${definition.erc} in ${definition.file} names the overage SKU ${definition.overageSku}, which no product file defines.`
				);
			}
			else if (overageSku.role !== ROLE_OVERAGE) {
				note(
					`Entitlement definition ${definition.erc} in ${definition.file} names the overage SKU ${definition.overageSku}, whose ${OPTION_KEY} in ${overageSku.file} is ${overageSku.role ? `"${overageSku.role}"` : 'not set'}, not "${ROLE_OVERAGE}".`
				);
			}
		}

		if (!allotment) {
			note(
				`Usage definition ${metric.erc} in ${metric.file} has a usage source and no SKU with the ${OPTION_KEY} "${ROLE_ALLOTMENT}" grants it. The generator reports a project only while an allotment SKU grants it the metric.`
			);
		}

		if (overagePricings.size > 1) {
			gap({
				detail: `The allotment definitions of ${metric.erc} name ${overagePricings.size} different pairs of overage SKU and overage rate. The generator prices no overage for a project that holds two of them.`,
				metric: metric.erc,
				severity: 'low',
				source: metric.file,
				title: `${metric.erc} has allotments with different overage pricing`,
			});
		}

		if (addOn && !metric.bucketSize) {
			note(
				`Usage definition ${metric.erc} in ${metric.file} has an add-on SKU and no overageBucketSize. The generator cannot measure an add-on bucket without it.`
			);
		}

		if (metric.notes.length) {
			metric.status = 'broken';
		}
	}

	// An entitlement definition with no usage definition link, a quantity,
	// and the name of a reported metric is a second grant of that metric
	// that the generator does not read. The name is the ERC of the usage
	// definition without at most one part before it and one part after it,
	// as "storage" is of experience-storage-monthly. The name "ram" is not
	// a name of experience-extensions-ram-monthly.

	for (const definition of unlinkedDefinitions) {
		if (!definition.skus.length) {
			continue;
		}

		const metric = [...metrics.values()].find(
			(candidate) =>
				candidate.usageSource &&
				_isMetricName(definition.name, candidate.erc)
		);

		if (!metric) {
			continue;
		}

		definition.metric = metric.erc;

		metric.unlinked.push(definition);

		gap({
			detail: `${definition.erc} in ${definition.file} has the name "${definition.name}", a quantity of ${definition.quantity}${definition.unit ? ` ${definition.unit}` : ''}, and no usage definition link. ${definition.skus.map((sku) => `SKU ${sku.erc} (${sku.label}) of ${sku.productName}`).join(', ')} grants it. The generator does not count it toward ${metric.erc}. Decide which definitions are the allotment of the metric, because a project that holds two linked allotments gets both quantities.`,
			metric: metric.erc,
			severity: 'info',
			source: definition.file,
			title: `${definition.erc} has the name of a reported metric and no usage definition link`,
		});
	}

	for (const metric of metrics.values()) {
		metric.unlinked.sort((a, b) => a.erc.localeCompare(b.erc));
	}

	const usedSkuERCs = new Set<string>();

	for (const metric of metrics.values()) {
		for (const definition of metric.definitions) {
			if (definition.overageSku) {
				usedSkuERCs.add(definition.overageSku);
			}

			for (const sku of definition.skus) {
				usedSkuERCs.add(sku.erc);
			}
		}
	}

	for (const sku of skus.values()) {
		if (!sku.role || usedSkuERCs.has(sku.erc)) {
			continue;
		}

		gap({
			detail:
				sku.role === ROLE_OVERAGE
					? `SKU ${sku.erc} (${sku.label}) of ${sku.productName} in ${sku.file} has the ${OPTION_KEY} "${sku.role}", and no entitlement definition names it as its overage SKU.`
					: `SKU ${sku.erc} (${sku.label}) of ${sku.productName} in ${sku.file} has the ${OPTION_KEY} "${sku.role}", and it grants no entitlement definition that links to a usage definition.`,
			metric: null,
			severity: 'low',
			source: sku.file ?? '',
			title: `SKU ${sku.erc} has the role "${sku.role}" and nothing uses it`,
		});
	}

	for (const sku of rolelessSkus) {
		gap({
			detail: `SKU ${sku.erc} (${sku.label}) of ${sku.productName} in ${sku.file} has no ${OPTION_KEY}, and its product declares the option for another SKU. ${usedSkuERCs.has(sku.erc) ? 'It grants a definition of a metric, so the generator skips every project that holds it.' : 'The generator ignores it. Give it a role when it is a plan, a bucket, or an overage SKU of a metric.'}`,
			metric: null,
			severity: 'info',
			source: sku.file ?? '',
			title: `SKU ${sku.erc} has no role on a product that declares one`,
		});
	}

	rolelessSkus.sort(
		(a, b) =>
			(a.productName ?? '').localeCompare(b.productName ?? '') ||
			a.label.localeCompare(b.label)
	);

	return {
		actions,
		data: {
			gaps,
			generated: new Date().toISOString().slice(0, 10),
			metrics: [...metrics.values()].sort((a, b) =>
				a.erc.localeCompare(b.erc)
			),
			rolelessSkus,
			roles: ROLES,
		},
		problems,
	};
}

/**
 * Returns a name for the SKU. A Salesforce SKU has its product ID as its
 * name, so the name comes from the product option value that the SKU
 * selects, such as "Storage (1 GiB) - Supplemental".
 */
function _getSkuLabel(product: any, sku: any): string {
	const names: string[] = [];

	for (const skuOption of sku.skuOptions ?? []) {
		if (skuOption.key === OPTION_KEY) {
			continue;
		}

		const value = (product.productOptions ?? [])
			.find((productOption: any) => productOption.key === skuOption.key)
			?.productOptionValues?.find(
				(productOptionValue: any) =>
					productOptionValue.key === skuOption.value
			);

		if (value?.name?.en_US) {
			names.push(value.name.en_US);
		}
	}

	return names.join(', ') || sku.sku || sku.externalReferenceCode;
}

function _getUsageSourceKeys(): Set<string> {
	const keys = new Set<string>();

	for (const file of listFiles(USAGE_SOURCE_DIR, (filePath) =>
		filePath.endsWith('UsageSource.java')
	)) {
		const match = /String KEY\s*=\s*"([^"]+)"/.exec(
			fs.readFileSync(file, 'utf8')
		);

		if (match) {
			keys.add(match[1]);
		}
	}

	return keys;
}

function _isMetricName(name: string, metricERC: string) {
	const index = `-${metricERC}-`.indexOf(`-${name}-`);

	if (index < 0) {
		return false;
	}

	const before = metricERC.slice(0, index).split('-').filter(Boolean);
	const after = metricERC
		.slice(index + name.length)
		.split('-')
		.filter(Boolean);

	return before.length <= 1 && after.length <= 1;
}

function _isConvertible(fromUnit: null | string, toUnit: null | string) {
	const from = fromUnit?.toLowerCase() || null;
	const to = toUnit?.toLowerCase() || null;

	if (from === to) {
		return true;
	}

	if (!from) {
		return !BYTE_UNITS.has(to!);
	}

	if (!to) {
		return !BYTE_UNITS.has(from);
	}

	return BYTE_UNITS.has(from) === BYTE_UNITS.has(to);
}

/**
 * Returns the items of a batch file, or none when the file does not exist,
 * as at a ref from before the file.
 */
function _items(filePath: string): any[] {
	if (!fs.existsSync(filePath)) {
		return [];
	}

	return readJSON<{items: any[]}>(filePath).items ?? [];
}
