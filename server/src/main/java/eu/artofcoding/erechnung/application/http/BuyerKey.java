package eu.artofcoding.erechnung.application.http;

/**
 * One buyer of the stored invoices: the tenant of the invoice number and the customer number. Two
 * tenants can give the same customer number to two customers.
 */
record BuyerKey(int tenant, String id) {}
