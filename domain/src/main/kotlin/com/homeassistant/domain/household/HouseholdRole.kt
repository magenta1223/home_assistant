package com.homeassistant.domain.household

/** What a member may do in their household. Each role's permissions are fixed here rather than stored. */
enum class HouseholdRole(private val permissions: Set<Permission>) {
    ADMIN(setOf(Permission.MANAGE_MEMBERS, Permission.VIEW_IMPORT_STATUS)),
    MEMBER(emptySet()),
    ;

    /** Whether this role grants [permission]. */
    fun grants(permission: Permission): Boolean = permission in permissions
}

/** An action in a household that only some roles may take. */
enum class Permission {
    /** Inviting people into the household and managing its members. */
    MANAGE_MEMBERS,

    /** Seeing how the imports the household's members submitted are going. */
    VIEW_IMPORT_STATUS,
}
