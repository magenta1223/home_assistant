import { HttpError, jsonRequest, request } from './http';

export type HouseholdRole = 'ADMIN' | 'MEMBER';

export interface HouseholdMember {
  userId: string;
  name: string;
  role: HouseholdRole;
}

export interface CreatedInvitation {
  code: string;
  expiresAt: string;
}

export interface UnusedInvitation {
  invitationId: string;
  invitedBy: string;
  expiresAt: string;
}

/** The members of the caller's household. */
export async function listMembers(): Promise<HouseholdMember[]> {
  return (await request<{ members: HouseholdMember[] }>('/api/household/members')).members;
}

/** Gives a member another role; answers 409 when it would leave the household without an admin. */
export function changeMemberRole(userId: string, role: HouseholdRole): Promise<void> {
  return request(`/api/household/members/${encodeURIComponent(userId)}/role`, jsonRequest('PUT', { role }));
}

/** Removes a member from the household; answers 409 when it would leave the household without an admin. */
export function removeMember(userId: string): Promise<void> {
  return request(`/api/household/members/${encodeURIComponent(userId)}`, { method: 'DELETE' });
}

/** Creates a one-time invitation code to join the household. */
export function createInvitation(): Promise<CreatedInvitation> {
  return request('/api/household/invitations', { method: 'POST' });
}

/** The invitations nobody has used yet. */
export async function listUnusedInvitations(): Promise<UnusedInvitation[]> {
  return (await request<{ invitations: UnusedInvitation[] }>('/api/household/invitations')).invitations;
}

/** Revokes an unused invitation. */
export function revokeInvitation(invitationId: string): Promise<void> {
  return request(`/api/household/invitations/${encodeURIComponent(invitationId)}`, { method: 'DELETE' });
}

/** Whether the caller is a household admin: the admin import backlog answers only an admin. */
export async function isHouseholdAdmin(): Promise<boolean> {
  return (await fetch('/api/admin/import-jobs')).ok;
}

/** Starts a household with the caller as its admin; answers 409 when the caller is already in one. */
export async function createHousehold(): Promise<HouseholdMember[]> {
  return (await request<{ members: HouseholdMember[] }>('/api/household', { method: 'POST' })).members;
}

/** Joins the household of an invitation code; answers 400 for a wrong, used or expired code and 409 when already in one. */
export async function joinHousehold(code: string): Promise<HouseholdMember[]> {
  return (await request<{ members: HouseholdMember[] }>('/api/household/join', jsonRequest('POST', { code }))).members;
}

/** Whether a household-only route refused the caller because they are in no household yet. */
export function isOutsideHousehold(error: unknown): boolean {
  return error instanceof HttpError && error.status === 403;
}
