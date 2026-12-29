-- What an agent proposed to remember for a user, kept until the user saves or dismisses it.
CREATE TABLE knowledge_proposals (id TEXT NOT NULL PRIMARY KEY, proposed_to TEXT NOT NULL, household_id TEXT NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, proposed_at BIGINT NOT NULL);
CREATE INDEX knowledge_proposals_proposed_to_household_id ON knowledge_proposals (proposed_to, household_id);
