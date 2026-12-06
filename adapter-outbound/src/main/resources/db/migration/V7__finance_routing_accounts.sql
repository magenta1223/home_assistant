-- Each user designates at most one routing account, the payment method their month of money flow is read from.
CREATE TABLE finance_routing_accounts (user_id TEXT NOT NULL PRIMARY KEY, payment_method TEXT NOT NULL);
