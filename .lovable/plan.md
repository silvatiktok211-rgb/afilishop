I will implement a verification badge system with three levels (Blue Verified, Orange Partner/Premium, and Gold VIP) that can only be managed by administrators.

### Technical Details

1.  **Database Updates**:
    *   Add `verification_type` column to the `profiles` table with values: `none`, `verified`, `partner`, `vip`.
    *   Add a check constraint to ensure only valid types are used.
    *   Implement a database trigger to ensure only administrators can modify the verification type of any user profile.

2.  **Server Functions**:
    *   Update `listUsersWithRoles` to return the `verification_type` for each user.
    *   Create a new server function `setUserVerification` to allow admins to change a user's verification status.

3.  **Frontend Components**:
    *   Create `src/components/VerificationBadge.tsx` using `framer-motion` for smooth animations (pulse and shine effects).
    *   The badges will have distinct styles:
        *   **Verified**: Blue with a checkmark icon.
        *   **Partner/Premium**: Orange with a sparkle or star icon.
        *   **VIP**: Gold/Yellow with a crown or shield icon.

4.  **UI Integration**:
    *   **Admin Panel**: Update `src/routes/_app/admin/usuarios.tsx` to include a dropdown for managing verification types.
    *   **User Profile**: Add the badge next to the user's name in `src/routes/_app/conta.tsx` and the settings page.
    *   **Generic Usage**: Ensure the badge is displayed wherever user names appear across the application.

### Visual Style
*   **Blue (Verified)**: `#3b82f6` with a subtle pulse.
*   **Orange (Partner)**: `#f97316` with a gentle glow.
*   **Gold (VIP)**: Gradient from `#f59e0b` to `#fbbf24` with a "shine" sweep animation.
