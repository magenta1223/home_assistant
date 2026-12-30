export type Visibility = 'HOUSEHOLD' | 'RESTRICTED';

/** Who may see something: the whole household, or only the allowed members. */
export interface Access {
  visibility: Visibility;
  allowedUserIds: string[];
}
