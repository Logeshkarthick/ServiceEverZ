package com.rvz.serviceeverz.exceptions;

/**
 * Thrown when an action is restricted to a specific role (e.g. ITSM_MANAGER)
 * and the caller does not have that role.
 */
public class UnauthorizedAccessException extends RuntimeException {
	public UnauthorizedAccessException(String message) {
		super(message);
	}
}
