package com.mitienda.credit.domain;

/**
 * Kind of credit ledger entry: a charge increases debt and a payment reduces it.
 */
public enum CreditMovementType {
	CHARGE,
	PAYMENT
}
