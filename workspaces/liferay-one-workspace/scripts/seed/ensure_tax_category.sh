#!/usr/bin/env bash

cd "$(dirname "${BASH_SOURCE[0]}")"

source ../_common.sh

# The app publish flow gives each new app the "General - Electronically Supplied
# Services" tax category, and it refuses to create the app when that tax
# category does not exist (LPD-110768). UAT and production have the tax category.
# A new local environment has none, so every app submission fails.
#
# Liferay has no headless API that writes a tax category: the
# headless-commerce-admin-channel tax categories resource is read only, and the
# batch engine has no import for it. This step therefore sends a request to the
# action URL of the Tax Categories portlet with an admin session, the same way
# bootstrap/create_dxp_oauth_application.sh uses the OAuth2 admin portlet. The
# step is idempotent: it does nothing when a tax category with the name exists.
# The external reference code is the one that the migration scripts of
# liferay-one/scripts look for.
#
# 2026.Q1 has no tax category path by external reference code, and its tax
# categories have no external reference code in a response. The check
# therefore finds the tax category by its name. The list comes from the search
# index, so a new tax category is not in the list at once.

TAX_CATEGORY_EXTERNAL_REFERENCE_CODE="GENERAL-ELECTRONICALLY-SUPPLIED-SERVICES"
TAX_CATEGORY_NAME="General - Electronically Supplied Services"
TAX_CATEGORY_PORTLET="com_liferay_commerce_product_tax_category_web_internal_portlet_CPTaxCategoryPortlet"

TAX_CATEGORY_URL="${LIFERAY_URL}/group/control_panel/manage?p_p_id=${TAX_CATEGORY_PORTLET}&p_p_state=maximized"

function main {
	_require_local_seed_target

	_acquire_oauth_token

	local status=0

	_has_tax_category || status=${?}

	if [[ ${status} -eq 0 ]]
	then
		echo "The tax category ${TAX_CATEGORY_NAME} exists."

		return 0
	fi

	if [[ ${status} -ne 1 ]]
	then
		return 1
	fi

	_log_in || return 1

	local p_auth

	p_auth=$(_curl_session "${TAX_CATEGORY_URL}&p_p_lifecycle=0" | _read_auth_token || true)

	if [[ -z ${p_auth} ]]
	then
		echo "Unable to read the authentication token of the Tax Categories portlet." >&2

		return 1
	fi

	local add_status

	add_status=$(
		_curl_session \
			--data-urlencode "_${TAX_CATEGORY_PORTLET}_cmd=add" \
			--data-urlencode "_${TAX_CATEGORY_PORTLET}_cpTaxCategoryId=0" \
			--data-urlencode "_${TAX_CATEGORY_PORTLET}_externalReferenceCode=${TAX_CATEGORY_EXTERNAL_REFERENCE_CODE}" \
			--data-urlencode "_${TAX_CATEGORY_PORTLET}_name_en_US=${TAX_CATEGORY_NAME}" \
			--output /dev/null \
			--request POST \
			--write-out "%{http_code}" \
			"${TAX_CATEGORY_URL}&p_p_lifecycle=1&_${TAX_CATEGORY_PORTLET}_jakarta.portlet.action=%2Fcp_tax_category%2Fedit_cp_tax_category&p_auth=${p_auth}")

	local elapsed=0

	until _has_tax_category
	do
		if [[ ${elapsed} -ge 60 ]]
		then
			echo "Unable to add the tax category ${TAX_CATEGORY_NAME}. The portlet action answered with status ${add_status}, and the tax category is not in the list after ${elapsed} seconds." >&2

			return 1
		fi

		sleep 5

		elapsed=$((elapsed + 5))
	done

	echo "Added the tax category ${TAX_CATEGORY_NAME}."
}

# Returns 0 when the tax category exists, 1 when it does not, and 2 when the
# list cannot be read.

function _has_tax_category {
	local response

	response=$(
		_curl \
			--data-urlencode "pageSize=200" \
			--data-urlencode "search=${TAX_CATEGORY_NAME}" \
			--get \
			--write-out "\n%{http_code}" \
			"${LIFERAY_URL}/o/headless-commerce-admin-channel/v1.0/tax-categories")

	local status="${response##*$'\n'}"

	if [[ ${status} != "200" ]]
	then
		echo "Unable to read the tax categories. The server answered with status ${status}." >&2

		return 2
	fi

	python3 -c "
import json
import sys

name = sys.argv[1]

items = json.loads(sys.stdin.read()).get('items', [])

sys.exit(0 if any(item['name'].get('en_US') == name for item in items) else 1)
" "${TAX_CATEGORY_NAME}" <<< "${response%$'\n'*}"
}

main "${@}"