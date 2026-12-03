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
# batch engine has no import for it. This step therefore drives the action URL
# of the Tax Categories portlet with an admin session, the same way
# bootstrap/create_dxp_oauth_application.sh drives the OAuth2 admin portlet. The
# step is idempotent: it does nothing when a tax category with the name exists.

LOGIN_PORTLET="com_liferay_login_web_portlet_LoginPortlet"
TAX_CATEGORY_EXTERNAL_REFERENCE_CODE="GENERAL_ELECTRONICALLY_SUPPLIED_SERVICES"
TAX_CATEGORY_NAME="General - Electronically Supplied Services"
TAX_CATEGORY_PORTLET="com_liferay_commerce_product_tax_category_web_internal_portlet_CPTaxCategoryPortlet"

TAX_CATEGORY_URL="${LIFERAY_URL}/group/control_panel/manage?p_p_id=${TAX_CATEGORY_PORTLET}&p_p_state=maximized"

function main {
	_require_local_seed_target

	_acquire_oauth_token

	if _has_tax_category
	then
		echo "The tax category ${TAX_CATEGORY_NAME} exists."

		return 0
	fi

	local cookie_jar

	cookie_jar=$(mktemp)

	trap "rm -f '${cookie_jar}'" EXIT

	_log_in "${cookie_jar}" || return 1

	local p_auth

	p_auth=$(_curl_session "${cookie_jar}" "${TAX_CATEGORY_URL}&p_p_lifecycle=0" | _read_auth_token || true)

	if [[ -z ${p_auth} ]]
	then
		echo "Unable to read the authentication token of the Tax Categories portlet." >&2

		return 1
	fi

	_curl_session "${cookie_jar}" \
		--data-urlencode "_${TAX_CATEGORY_PORTLET}_cmd=add" \
		--data-urlencode "_${TAX_CATEGORY_PORTLET}_cpTaxCategoryId=0" \
		--data-urlencode "_${TAX_CATEGORY_PORTLET}_externalReferenceCode=${TAX_CATEGORY_EXTERNAL_REFERENCE_CODE}" \
		--data-urlencode "_${TAX_CATEGORY_PORTLET}_name_en_US=${TAX_CATEGORY_NAME}" \
		--output /dev/null \
		--request POST \
		"${TAX_CATEGORY_URL}&p_p_lifecycle=1&_${TAX_CATEGORY_PORTLET}_jakarta.portlet.action=%2Fcp_tax_category%2Fedit_cp_tax_category&p_auth=${p_auth}"

	if ! _has_tax_category
	then
		echo "Unable to add the tax category ${TAX_CATEGORY_NAME}." >&2

		return 1
	fi

	echo "Added the tax category ${TAX_CATEGORY_NAME}."
}

function _curl_session {
	local cookie_jar="${1}"

	shift

	curl \
		--cookie "${cookie_jar}" \
		--cookie-jar "${cookie_jar}" \
		--silent \
		"${@}"
}

function _has_tax_category {
	_curl \
		--fail \
		--get \
		--data-urlencode "search=${TAX_CATEGORY_NAME}" \
		"${LIFERAY_URL}/o/headless-commerce-admin-channel/v1.0/tax-categories" |
		python3 -c "
import json
import sys

name = sys.argv[1]

items = json.load(sys.stdin).get('items', [])

sys.exit(0 if any(item['name'].get('en_US') == name for item in items) else 1)
" "${TAX_CATEGORY_NAME}"
}

function _log_in {
	local cookie_jar="${1}"

	local login_url="${LIFERAY_URL}/web/guest/home?p_p_id=${LOGIN_PORTLET}&p_p_state=maximized"

	local p_auth

	p_auth=$(_curl_session "${cookie_jar}" "${login_url}" | _read_auth_token || true)

	_curl_session "${cookie_jar}" \
		--data-urlencode "_${LOGIN_PORTLET}_login=${LIFERAY_ADMIN_EMAIL}" \
		--data-urlencode "_${LOGIN_PORTLET}_password=${LIFERAY_ADMIN_PASSWORD}" \
		--location \
		--output /dev/null \
		--request POST \
		"${login_url}&p_p_lifecycle=1&_${LOGIN_PORTLET}_jakarta.portlet.action=%2Flogin%2Flogin&p_auth=${p_auth}"

	if ! grep --quiet $'\tID\t' "${cookie_jar}"
	then
		echo "Unable to log in to ${LIFERAY_URL} as ${LIFERAY_ADMIN_EMAIL}." >&2

		return 1
	fi
}

function _read_auth_token {
	grep --extended-regexp --only-matching "authToken: '[A-Za-z0-9]+'" | head --lines 1 | cut --delimiter "'" --fields 2
}

main "${@}"