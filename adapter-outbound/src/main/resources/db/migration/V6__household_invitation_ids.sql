-- Invitations get their own id, inviter and creation time, so admins can list and revoke them. Unused invitations,
-- which expire within a day, are dropped rather than given an inviter they never recorded.
DROP TABLE household_invitations;
CREATE TABLE household_invitations (invitation_id TEXT NOT NULL PRIMARY KEY, code_hash TEXT NOT NULL, household_id TEXT NOT NULL, invited_by TEXT NOT NULL, created_at BIGINT NOT NULL, expires_at BIGINT NOT NULL, CONSTRAINT fk_household_invitations_household_id__household_id FOREIGN KEY (household_id) REFERENCES households(household_id) ON DELETE RESTRICT ON UPDATE RESTRICT);
CREATE UNIQUE INDEX household_invitations_code_hash ON household_invitations (code_hash);
