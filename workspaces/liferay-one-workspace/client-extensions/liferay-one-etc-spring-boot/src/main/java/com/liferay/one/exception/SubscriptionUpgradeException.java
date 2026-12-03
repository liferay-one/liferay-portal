/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.exception;

/**
 * @author Ricardo Mariz
 */
public class SubscriptionUpgradeException extends Exception {

	public SubscriptionUpgradeException() {
	}

	public SubscriptionUpgradeException(String message) {
		super(message);
	}

	public SubscriptionUpgradeException(String message, Throwable throwable) {
		super(message, throwable);
	}

	public SubscriptionUpgradeException(Throwable throwable) {
		super(throwable);
	}

}