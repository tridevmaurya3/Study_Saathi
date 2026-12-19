# Project UI requirements

Apply these owner-mandated rules to every new or changed app-owned UI, including integration work, in addition to existing architecture and data-safety requirements.

- Match the current app's approved theme, palette, typography, spacing, icon styling, rounded headers/cards and compact layout. Inspect the corresponding existing screen and reusable UI components before implementing.
- Reuse the existing app-themed widgets, styles, color resources, and drawables for pages, tabs, filters, chips, buttons, menus, dropdowns, date/time pickers, input fields, dialogs, popups, and status/error/empty/loading/disabled states. Do not ship unstyled platform widgets, default Android alerts, default Toasts or generic popups for app-owned interactions.
- Preserve the existing behavior, accessibility (focus, readable contrast, touch targets, long labels), scrolling, keyboard handling and stored user data. Do not fabricate a new visual design when the current app already establishes a pattern.
- Android-owned permission, account, biometric and other OS/system surfaces must retain their platform-required UI; theme the surrounding app-owned flow instead.
- Review all entry points and interaction states of every changed screen against the existing theme before delivery. Build and test using the project's existing validation workflow. Distinguish source/CI checks from actual device or emulator visual verification; never claim unperformed checks.
- For Study Saathi / Family Hub integration, each app uses its own theme and components, not the other app's visual theme. Do not add UI controls that imply functionality is live when it is not.

- Cross-app entry points, cards, menus and open-app actions must use the other app's actual current launcher artwork at a context-appropriate size, preserving original colors (no tint or generic replacement). Use the host app theme for the surrounding controls. Maintain the bundled brand asset when the source app icon changes.
