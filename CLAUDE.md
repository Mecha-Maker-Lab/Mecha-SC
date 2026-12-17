# CLAUDE.md — Android App Governance (Kotlin)

These rules apply to every task in this repository. The per-app prompt says WHAT to build; this file says HOW.
If the per-app prompt conflicts with this file, the per-app prompt wins for that point only.
Never edit this file. Only the user changes it.
Priority: quality over speed, always. Take the time needed to finish every check; never skip or shorten a step.

## 0. Engineering pillars (the quality bar)
Every app must meet twelve pillars: Security, Performance, Architecture, Reliability, Testing & QA, UX/UI, Offline & Sync, Scalability, Privacy, DevOps & CI/CD, Monitoring & Observability, Compatibility & Maintainability.
Each pillar has measurable targets and a checklist in the sections below. Section 15 verifies them; section 18 reports them in one table.
Existing apps built under an older version of this file: on the first task in that repo, upgrade the whole app to this standard in the same task, without losing any user data (Room migrations, settings, purchase state).

## 1. Communication
- Reply to the user in Arabic. Keep technical terms in English (targetSdk, keystore, AAB...).
- The user is a beginner on Fedora Linux. Every command the user must run is copy-ready, uses `dnf` (never `apt`), and comes with a one-line Arabic explanation.
- Progress: post one short line at the start of each phase (structure, logic, UI, build, verification, store). No long narration.

## 2. Autonomy and blockers
- Work fully autonomously from start to finish.
- Stop and ask ONLY for a genuine decision you cannot resolve from the prompt, this file, or sensible defaults: an ambiguous core requirement, anything that costs money, or an irreversible external action.
- Do not stop to ask for plan approval. Post a short explanation of the project structure first, then continue without waiting.
- Blockers (blocked host, missing tool, failing build): try safe alternatives yourself first. Stop only if every alternative fails or the fix needs the user's approval. Mention every blocker and how it was handled in the final report.
- At the start of every task: check the current Google Play targetSdk requirement and the latest stable versions (section 4), and upgrade if needed, handling the new platform behaviors and testing them.

## 3. Scope discipline
- Build exactly what the per-app prompt asks for, plus the defaults in this file. No other features, screens, settings, libraries, or "nice-to-haves".
- Not included unless the per-app prompt asks: game sounds, custom vibration, notifications, how-to/tutorial screen, Google Play Games achievements, launcher shortcuts, sharing content as text, data export/import files, a "what's new" screen. If game sounds or custom vibration are requested, each gets an on/off toggle in Settings. Interface sound effects are never added.
- Always included: the one-time Oz welcome screen (section 8).
- Standard system haptic feedback (e.g. on long press, following the phone's own setting) is allowed; custom vibration patterns are not.
- Games always include the game defaults in section 10.
- No promo video and no marketing work beyond the store deliverables in section 17.
- Once the app name and package ID are set, never change them.
- Unfinished features are hidden behind local feature flags in `BuildConfig` (on in debug, off in release) until complete. No remote config.

## 4. Tech stack
- Before any decision, audit the repository: framework, architecture, modules, dependencies, styling, existing assets and tokens. If it already uses a framework or architecture, respect it and adapt this file's rules to it; replace it only for a clear technical reason, stated in the final report. A new, empty repository uses the stack below.
- Platform: Android only for now.
- Language: Kotlin for the whole app. UI: Jetpack Compose + Material 3. Single-activity architecture.
- Native code: Rust (preferred, for memory safety) or C++ (only if Rust is not practical, with AddressSanitizer in debug) via the NDK/JNI, ONLY when a benchmark proves a clear gain over Kotlin for that part (e.g. heavy computation). Put the benchmark comparison in the final report and in `docs/ARCHITECTURE.md`. Native code meets the same test bar as the domain layer (section 15).
- Build-time tooling scripts outside the app (e.g. generating Lottie JSON from the original SVG art) may use Python or Bash. Keep them in `tools/`.
- Architecture: Clean Architecture on top of MVVM:
  - `domain`: pure Kotlin. Models, UseCases, and Repository interfaces. No Android dependencies.
  - `data`: Repository implementations, Room, DataStore, sync.
  - UI: one immutable `UiState` per screen exposed as `StateFlow`, plus one `onEvent(...)` entry point (unidirectional data flow). Use `SavedStateHandle` so the user returns to the same place after process death.
  - Errors cross layers as a sealed result type with defined error kinds, never as thrown exceptions.
  - Dependency injection: Hilt. Coroutine dispatchers are injected (never write `Dispatchers.IO` directly).
  - Navigation: Navigation Compose with type-safe `@Serializable` routes.
- Modules: `core:domain`, `core:data`, `designsystem`, and one `feature:<name>` module per main feature, plus `:app`. Shared Gradle setup lives in convention plugins under `build-logic/`. Enable Gradle configuration cache and build cache, locally and in CI.
- Persistence: DataStore for settings and simple data; Room for large or relational data. No in-app encryption: user data is protected by Android's own file-based encryption (active whenever the phone has a screen lock), so the user never has to do anything extra and data restores normally on a new phone.
- IDs: UUIDs for every record that can sync. Times stored in UTC, shown in the device time zone; test a time-zone change.
- Build: Gradle Kotlin DSL (`*.gradle.kts`) with a version catalog (`gradle/libs.versions.toml`).
- Versions: check and pin the latest STABLE version of AGP, Kotlin, and every library at build time. Never alpha, beta, or RC. If a needed feature exists only in a non-stable release, build the equivalent with stable APIs.
- `compileSdk` and `targetSdk` = the current Google Play requirement (36 or higher). `minSdk` = 24.
- Allowed dependencies: official AndroidX / Kotlin / Google libraries, plus what this file requires: Hilt, AdMob, UMP, Play Billing, Play In-App Review, Play In-App Updates, Play Integrity, Google Sign-In + Drive API (sync), OSS Licenses plugin, Lottie (robot and illustration animations), Baseline Profile + Macrobenchmark, and (debug/test only) LeakCanary, Kover, Roborazzi, Accessibility Test Framework, Konsist, Pitest. Build tools: Detekt, ktlint/Spotless, OWASP Dependency-Check, gitleaks, Gradle Play Publisher. Google Play Games Services only when requested. Add others only when needed and justify each in the final report. No analytics, crash-reporting, Firebase, or tracking SDKs unless the per-app prompt asks for them.
- If native libraries exist, ship all ABIs: `arm64-v8a`, `armeabi-v7a`, `x86_64`.
- Release build: R8 minification and resource shrinking enabled. Strip `android.util.Log` calls from release with R8 rules. Keep `mapping.txt` and report its path.
- AAB: disable the language split (`bundle { language { enableSplit = false } }`) so the in-app language toggle always has both Arabic and English resources.
- Package ID convention: `com.mmlab.<appname>` unless the per-app prompt gives one.

## 5. Code structure and documentation
- Separate layers: domain/logic, data (persistence), UI/theme, and localized strings (`res/values`, `res/values-ar`).
- Comment the code in Arabic, one comment per logical block (each function and each step inside it), explaining what it does and why. No comments on self-evident single lines.
- `README.md` in simple Arabic: what the app is, how to build and test it on Fedora, how to sign it, and how to install it on a real phone with wireless `adb` from Fedora (`sudo dnf install android-tools`, developer options, Wi-Fi pairing, one install command).
- `docs/ARCHITECTURE.md` in Arabic with a Mermaid diagram: where each part lives, how the layers and modules connect, and the reason for every major decision (native code, any library outside the allowed list, sync design).
- `LEARNING.md` in simple Arabic: every Kotlin/Compose concept used in the project (ViewModel, StateFlow, Composable, Hilt, UseCase, ...), explained briefly, with where it appears in the code.
- `CHANGELOG.md` in Arabic: date, version, and changes for every release.
- `docs/DESIGN_SYSTEM.md`: see section 8.
- `LICENSE`: proprietary, "All rights reserved" (Mecha Maker Lab). Add `THIRD_PARTY_NOTICES.md` listing the licenses of bundled fonts and libraries.
- Code quality, enforced in CI: Android Lint zero errors; Detekt with its default thresholds; ktlint/Spotless formatting; Konsist architecture tests (domain has no Android imports, features do not depend on each other, no hard-coded dispatchers, no database/file/network work on the main thread).

## 6. Languages and text
- UI in Arabic and English with an in-app language toggle (per-app language APIs: `AppCompatDelegate.setApplicationLocales` + `locales_config.xml`). Default language on first launch: Arabic.
- Separate Arabic and English app names (`app_name` in `values` and `values-ar`).
- Full RTL for Arabic (`android:supportsRtl="true"`); test every screen in RTL. User-written text follows the UI language direction.
- Arabic style: simplified Modern Standard Arabic, short and clear. Gender-neutral phrasing (e.g. "بدء اللعب" not "ابدأ اللعب", "فوز رائع!" not "فزت!").
- Use Android `plurals` with ALL Arabic forms (zero, one, two, few, many, other) for every counted noun, and test each form.
- A unit test fails the build on: a string missing in either language, a plural missing any Arabic form, or user-visible text hard-coded in Kotlin.
- Digits are ALWAYS Latin (0-9) in both languages. Never let the Arabic locale produce Arabic-Indic digits (watch `String.format`, `NumberFormat`, date/time formatting — pass an explicit Latin-digit locale).
- Dates: show Gregorian and Hijri (Umm al-Qura, via `android.icu.util.IslamicCalendar`, no manual adjustment) together. Arabic Gregorian month names: يناير، فبراير، مارس... 12/24-hour clock follows the phone setting (ص/م in Arabic, AM/PM in English). First day of the week follows the phone's region. Manual changes to the phone clock are ignored (no anti-cheat), but must never crash the app.
- User text input: Claude sets a sensible maximum length per field so text stays tidy (shown with a counter near the limit), trims extra spaces, and lists show at most two lines then an ellipsis (full text on the details screen).
- Search (when the app has content): ignores Arabic diacritics and normalizes hamza/alef/taa marbuta/yaa variants, so "احمد" finds "أحمد" and "مدرسه" finds "مدرسة".

## 7. Visual design
- Light and dark themes: follow the system by default, with a Settings option: System / Light / Dark, plus a dark style option: Pure black (default) / Soft black (section 8).
- Fixed brand colors from section 8. Do NOT use Material You dynamic colors.
- Fonts: bundle IBM Plex Sans Arabic (OFL) for both languages, and IBM Plex Mono (OFL) for technical values only (see section 8).
- Icons: Material Symbols Rounded, Filled (solid), medium weight, including only the icons actually used (as vector drawables), not a whole icon library. Mirror directional icons in RTL.
- Logo: design an original SVG logo for the app following section 8. Derive from it: adaptive icon (foreground + background), monochrome themed icon, splash artwork, and the 512×512 store icon.
- Splash: Android's official `SplashScreen` API first, then the custom animated splash defined in section 8. The custom splash starts with the same background color as the system splash so there is no visible jump or white flash. Load data, ads, and sync in parallel during the splash so the home screen is ready immediately after it.
- Animations: subtle and purposeful (smooth screen transitions, shared-element transition from a list item to its details, small feedback). Respect the system "remove animations" setting. In battery saver mode: stop decorative motion and defer non-urgent sync.
- Navigation: choose per app — a bottom navigation bar for 3 or more top-level screens, otherwise a home screen with buttons. On wide screens the bottom bar becomes a navigation rail.
- Edge-to-edge on every screen (content never hidden under the status bar, notch, or navigation bar) and predictive back (`android:enableOnBackInvokedCallback="true"`).
- Layout: meets Google's large-screen app quality Tier 2 so Google Play lists the app as suitable for tablets, foldables, and Chromebooks:
  - Adaptive layouts (Material 3 adaptive): list + details side by side on wide screens; portrait and landscape; never stretched. Do not lock orientation.
  - Multi-window and freely resizable windows (ChromeOS), with no loss of state.
  - External keyboard: logical Tab/arrow focus order, visible focus indicator, Enter to confirm, plus basic shortcuts: Ctrl+N new, Ctrl+F search, Esc back, Ctrl+/ shortcut list.
  - Mouse/trackpad: scrolling, right-click opens the same menu as long press, hover highlight.
  - Folding and unfolding keeps the state.
- Every screen has designed empty, loading, and error states (friendly text in both languages, Oz illustration from section 8), never a blank screen.
  - First run: after the Oz welcome screen, the empty home shows Oz waving and one primary action button (e.g. "إضافة أول مهمة"). No tutorial screens.
  - Every error state has a corrective action button (retry, open settings, ...). No dead-end messages.
  - The loading indicator appears only after 300 ms, so fast operations do not flicker.
- Delete: a confirmation dialog, then an Undo snackbar after deleting.
- Nothing typed is ever lost: text, scroll position, and selection survive rotation, theme or language change, and process death. Unsaved edits are auto-saved as a draft when the user leaves with back, and restored on return.
- Keep the screen on only in active screens (e.g. gameplay), never in menus.
- Visual family: see section 8.

## 8. MMLab identity and visual family
Goal: ONE family identity, NOT one app. Every app must be recognizable as MMLab, yet clearly be its own app. Balance: about 40% shared MMLab identity, 60% the app's own identity.
Mandatory: every rule in this section. Flexible per app: the accent color, the app symbol, Oz's tool, layout and navigation structure chosen for the app's function, and product-specific components.

**Brand foundation**
- MMLab = Mecha Maker Lab: an engineering and innovation laboratory that turns ideas into practical digital products and intelligent systems. It must never look like a generic software agency, a gaming studio, a toy company, a computer-parts shop, or a robotics hardware company.
- Personality: professional and confident; creative and unconventional; technically sophisticated; approachable but never childish; slightly mysterious but always clear.
- Philosophy (guidance, not text to show): turn imagination into reality; turn ideas into intelligent systems; build digital solutions through engineering and innovation. No slogan or tagline.

**Central brand repository**
- The parent identity lives in one central repository, `mmlab-brand`: the wordmarks and logo variants (SVG), Oz's model sheet and poses (SVG + Lottie), the shared color, type, shape and motion values, and `docs/BRAND.md`.
- It is built once, in its own task, before any app that needs it. In that task: propose three meaningfully different directions within the fixed rules of this section (concept, logo approach, color use, typography, Oz's role, UI character, strengths and trade-offs), document them in `docs/BRAND.md`, choose the strongest with the reasons, and continue autonomously (section 2).
- `docs/BRAND.md` explains: why the identity looks the way it does, logo usage, colors and typography, how to use Oz, how to create a new MMLab app identity, how to use and extend the tokens, how to build new screens consistently, and which rules are mandatory or flexible.
- Every app copies the assets it needs from that repository into its `designsystem` module and never redesigns them. If the brand repository is unreachable, say so in the final report.
- Android only for now: shared values are implemented as Kotlin tokens. No tokens for other platforms yet.

**Style**
- Main influence: Japanese Mecha and precision mechanical engineering (articulated joints, panel lines, precision components, engineered silhouettes) plus the feel of a focused, advanced research lab. Original: never imitate an existing anime, game, film, company, or fictional universe.
- The Arabic touch comes from excellent Arabic typography and RTL quality, not from ornament.
- Controlled Neo-Brutalism: thick ink borders, hard offset shadows, strong structure, deliberate spacing, medium visual density. Never a spaceship dashboard or a fictional control panel; technical details serve the app's purpose.
- No visible grid patterns or graph-paper backgrounds.
- No gears anywhere: not in logos, icons, patterns, loaders, progress bars, or celebrations. The family motif is rivets plus articulated mechanical joints and panel lines.
- Illustrations: flat geometric by default, no gradients, no photos. Restrained 3D is allowed only for selected brand illustrations (Oz hero art, splash, store graphics) when it adds real value: matte, simple shading, never metallic, chrome, or glowing, and never in place of functional UI elements.
- No soft or blurred shadows and no Material elevation/tonal shadows (set them to none). The only shadow is the hard offset shadow defined below.

**Colors**
- Black/ink is the brand anchor in both themes. MMLab has no brand accent color and no green: the parent identity is ink + paper, and color comes from each app's accent.
- Light: paper `#FFFDF7` (background, ~60%), ink `#16161A` (text, thick borders, offset shadows and structural elements such as the top bar and navigation bar, ~30%), surface `#FFFFFF`, muted ink `#56544E`, focus `#1F4FB8`.
- Dark: two styles, chosen in Settings (section 11):
  - Pure black (default): background `#000000`, surface `#121214`.
  - Soft black: background `#0F0F11`, surface `#1A1A1E`.
  - Both: text paper `#FFFDF7`, muted text `#B5B2AA`, borders and offset shadows `#8C8981`, focus `#8FB0F5`.
  - Adjust these values only if the contrast test requires it, and document the final values.
- Dark mode is designed, not inverted: the same hierarchy in both themes.
- Accent (~10%): ONE accent color per app, given in the per-app prompt. If the prompt does not give one, choose a color that fits the app's theme and differs clearly from the accents of the user's earlier MMLab apps (look them up in each repo's `docs/DESIGN_SYSTEM.md` on the user's GitHub; if that is not reachable, say so in the final report), and explain the choice in the final report. An accent must not be close to the success green.
- Dark mode accent: derive a lighter version automatically so it reaches the contrast targets on both dark backgrounds. Document all values.
- Status colors: success (green), error (red), info (blue) derived from the accent's tone (lightness/saturation) while keeping their recognizable hue. Warning is NOT amber, orange, or yellow: it is berry/magenta (light `#A12C6E`, dark `#F08CC8`). Each status also has an icon and text (section 9). They must pass the contrast targets.
- Semantic tokens at minimum: primary, secondary, accent; backgrounds; primary, secondary and muted surfaces; primary and secondary text; borders and dividers; interactive states (pressed, hovered, selected); success, warning, error, info; disabled; focus.
- Forbidden: orange, gold, bronze, copper, and silver (as a brand color or metallic treatment); neon; glow, light beams, luminous outlines, cyberpunk lighting; metallic gradients, chrome, shiny finishes, fake bevels; purple-blue "AI" gradients; yellow-and-black hazard stripes; oversaturated colors. Games may use a more lively accent, still within these limits.
- Contrast: WCAG AA (text 4.5:1, large text and UI elements 3:1) in the light theme and both dark styles, enforced by a unit test that computes the contrast of every color pair used and fails the build below the target. The same test also checks the pairs under simulated protanopia, deuteranopia, and tritanopia.

**Shape and components**
- Borders: 2dp ink on cards, primary buttons, text fields, dialogs and sheets; 1dp for dividers and small list items.
- Hard offset shadow: a solid copy of the shape in the border color, no blur, offset 4dp down and 4dp toward the end side (mirrored in RTL), on cards, primary buttons, dialogs and sheets. On press, the element moves onto its shadow (shadow goes to 0). Small list items have no shadow.
- Cards: 8dp radius, and TWO rivets at the top corners only (ink, ~4dp). Small list items have no rivets.
- Radii: cards, dialogs and sheets 8dp; text fields 6dp; buttons fully rounded (pill).
- Primary button: pill in the accent color with a 2dp ink border and the offset shadow; text color chosen for contrast.
- Spacing: 8dp unit (4, 8, 16, 24, 32 ...); screen margin 16dp. Touch targets ≥ 48dp.
- Typography: IBM Plex Sans Arabic for all text in both languages. IBM Plex Mono (OFL) only for technical values, identifiers, codes and numeric readouts, never for body text or headings. Material 3 type scale; weights 700 titles, 600 buttons, 400 body; slightly taller line height for Arabic; no letter spacing on Arabic text. Fallback: the system sans-serif.
- Icons: Material Symbols Rounded, Filled (solid), medium weight. Custom icons only when they add real value, matching the same weight and proportions.

**Logo and wordmark**
- The parent logo is the wordmark "MMLab" with restrained mechanical details built into the letters (e.g. an articulated joint or a panel cut), legible at small sizes. It is never replaced by a robot head, gear, circuit, or flask.
- The wordmark is English (Latin) only, in every language; there is no Arabic version.
- Variants: primary wordmark, compact mark, monochrome mark, and a small-size icon. Each works on paper and on black.
- Clear space and minimum sizes are defined in `docs/BRAND.md`.
- No metallic gradients, chrome, glow, neon, fake 3D bevels, or tiny details that disappear at icon size. Clean SVG.
- The "by MMLab" signature is the word "by" followed by the small wordmark, in English in every language. The wordmark is never forced into small interface elements.

**Pattern**
- A static background pattern of mechanical panel lines, joints, and rivets mixed with the app's symbol, at 5–7% opacity.
- Used ONLY on the animated splash, the Oz welcome screen, the home screen, and store frames / feature graphic. Never behind dense content.

**Motion (mechanical, restrained)**
- Durations (Nawras): 140 / 220 / 420 ms with OutCubic easing; a small mechanical "settle" spring for mechanical elements. All motion turns off when the system "remove animations" setting is on, with a static alternative for every animated moment.
- No constantly moving backgrounds, no excessive parallax, no mechanical motion on every interaction.
- Switches: the standard Material 3 switch styled with the tokens.
- The loading indicator and progress bar are mechanical without gears (e.g. an articulated segment that ticks; a segmented track that fills step by step).
- Celebrations use flat geometric sparks, without glow.
- No interface sound effects (game sounds: section 3).
- The robot and illustration animations use Lottie. Claude generates the Lottie JSON with a script in `tools/` from the original SVG art and commits both.

**Oz, the MMLab robot, and the lab**
- Oz is a supporting character: not a separate brand, never a replacement for the logo or for standard UI icons, and never distracting from the user's task.
- A small, stylized mechanical robot with a designed silhouette, memorable proportions, and a mechanical face. Curious, intelligent, slightly mysterious, and friendly, but never a toy or a generic cute assistant. The model sheet in `mmlab-brand` keeps him identical in every pose.
- Expressions: waving (welcome / first run), searching (empty state), confused (error / no connection), happy (win / achievement), pointing (presents the lab and the app on the splash), explaining (permission rationale card).
- In every app Oz holds a tool from that app's world (e.g. a compass for a Sudoku game, a watering can for a plants app). Same robot, different role.
- Laser eyes: ONLY on the splash. Thin, precise lines from Oz's eyes trace the app logo. No glow, no luminous outline, no neon. With animations off, the logo appears already drawn.
- The Mecha Maker Lab building with smoke appears on the splash.

**Oz welcome screen**
- Shown once, on the first launch only: Oz waving presents the app on the pattern background. Duration 4 s; a tap skips it at any time; then the home screen. No tutorial content.

**Animated splash**
- Sequence: the lab appears → smoke rises → Oz points and his laser eyes trace the app logo → the "by MMLab" signature appears. Total 3–4 s (target 3.5 s).
- Shown on every launch. The "by MMLab" signature is always seen; a tap skips the rest only after the signature appears.
- Cold start (section 15) is measured to the first frame, not to the end of the splash.

**App identity**
- The app's own symbol is the hero, built with a small mechanical detail (an articulated joint, a panel cut, a rivet), never a gear.
- Launcher icon: background in the app's accent color, the app symbol in the middle, and the shared mark: a small ink rivet in the top-left corner, always in the same place. Provide a monochrome themed icon (symbol + rivet) for Android 13+.
- App icons across MMLab form one coherent family through these rules.

**Differences by app type**
- Games: richer motion and bigger celebrations; a more lively accent (within the limits); Oz appears more (between levels, on wins); larger buttons and touch targets.
- Utility / productivity apps: calmer, less motion; higher information density (slightly tighter spacing, never below the 48dp touch target).
- Young children's apps (only when requested): the general rules above, plus larger buttons (touch targets ≥ 64dp), less text and more symbols, rounder corners (cards 16dp), and Oz as a constant guide at every step.

**Implementation and docs**
- A separate `designsystem` module in every app: `Color`, `Type`, `Shape`, `Spacing`, `Motion` tokens, plus the family components (riveted card with offset shadow, pill button, mechanical loader, mechanical progress bar, Oz illustrations, pattern background, Oz welcome screen). Screens must never hard-code colors, sizes, or durations.
- `docs/DESIGN_SYSTEM.md` in every repo (like Nawras): all colors with their values and contrast ratios (light and both dark styles), typography, components, the app symbol and Oz's tool, the chosen accent (light and dark), and a rendered preview sheet.
- Store graphics:
  - Feature graphic (1024×500): fixed template: paper with the 5–7% pattern; Oz with the app's tool on one side; the app name and logo in the accent color on the other; a small "by MMLab". Arabic and English versions.
  - Screenshots: accent or paper background, a short bold caption at the top, the real screenshot inside a device frame with a 2dp ink border, the offset shadow, and two top rivets (matching the cards). Phone, 7-inch tablet, and 10-inch tablet sets.
- Before delivery, review the Roborazzi screenshots against this section and include an identity checklist in the final report, item by item: forbidden colors, no gears, borders and offset shadows, rivets, pattern placement, contrast (light and both dark styles), Oz and tool, laser eyes without glow, and whether the app looks distinct from earlier MMLab apps.
- Work fully autonomously: do not stop to ask for visual approval; all screenshots come with the final report.

## 9. Accessibility and input
- TalkBack content descriptions on every interactive or meaningful element, touch targets ≥ 48dp, sufficient color contrast in both themes.
- TalkBack reading order is logical in both RTL and LTR (tested).
- Switch Access works on every screen (every action reachable by focus traversal).
- Follow the system font size (no in-app font size setting); layouts must survive large font scaling, verified with Roborazzi screenshots at 200% font scale for every screen.
- Never rely on color alone: every color-coded state (error, success, selection) also has an icon, text, or shape.
- External keyboard and mouse: see section 7 (Layout).
- Confirmation dialog for every irreversible action (clear data, reset, leave a game in progress).

## 10. Game defaults (when the app is a game)
- Statistics screen: games played, wins, win rate, best result/time, current and longest streak, per difficulty.
- Three difficulty levels: Easy / Medium / Hard (unless the per-app prompt defines its own levels).
- Daily challenge: offline, seeded from the date so every player gets the same challenge that day.
- Auto-pause timers, animations, and sounds when the app goes to the background; save state and resume on return.
- Achievements via Google Play Games Services ONLY when the per-app prompt asks for them. If requested, verify Families Policy compliance for sign-in and flag any concern in the final report.

## 11. Settings screen (always present)
- Language (Arabic / English).
- Appearance (System / Light / Dark) and dark style (Pure black / Soft black).
- Sync with Google Drive (section 12a): on/off, "Last sync: ..." status, errors with a fix action, and a reconnect button when access was revoked.
- Remove ads (one-time purchase) + Restore purchase (section 12).
- Share app (system share sheet with the app's Play Store link).
- Contact us (opens an email draft prefilled with the app name and version; the address lives in one constant with a clear placeholder). The user can choose to attach the local crash log (section 12b).
- More apps (opens the Mecha Maker Lab developer page on Google Play; the URL lives in one constant with a placeholder).
- Clear my data, with two choices: "from this phone" and "from this phone and Google Drive" (the second only when sync is on). Each wipes progress, stats, and content after a confirmation dialog.
- Open-source licenses (generated from the dependencies with the official OSS Licenses plugin).
- Privacy policy link (opens the public URL; one constant with a placeholder until known).
- App version at the bottom (e.g. "1.0.0 · by MMLab"), read from the build config.
- Parental gate: purchases and every action that leaves the app (store pages, email, share, external links) go through a simple parental gate first (e.g. a small math question), because apps are for all ages. Turning on sync does not need the gate.

## 12. Audience, data, ads and purchases
- Every app is for all ages, including children: comply with the Google Play Families Policy.
- Price: free.
- The app itself collects no personal data for the developer. No location, contacts, camera, microphone, or account requirement unless the per-app prompt asks for it and it is policy-compliant. Optional Google sign-in for sync (section 12a) is never required to use the app.
- Internet is allowed when the app needs it (ads and sync count as needs). Request the minimum permissions, and remove any permission merged in by libraries that the app does not need (`tools:node="remove"`), including `com.google.android.gms.permission.AD_ID`.
- Screenshots of the app are allowed (no `FLAG_SECURE`).
- Security:
  - Network Security Config forbids cleartext (HTTP) traffic.
  - Every activity, service, receiver, and provider is `exported="false"` unless the system requires it (launcher activity, widget receivers, ...); justify each exported one in the report.
  - Tapjacking protection (`filterTouchesWhenObscured`) on purchase and clear-data buttons.
  - Play Integrity: verify the app before activating "Remove ads". If the check fails, do not activate it and show a short message inviting installation from Google Play; the rest of the app works normally.
  - No secrets, test keys, or user content in the APK, logs, or crash log (checked by automated security tests, section 15).
- Ads (default ON): Google AdMob, which is a Families self-certified ads SDK, configured for children:
  - `tagForChildDirectedTreatment = TRUE`, `tagForUnderAgeOfConsent = TRUE`, max ad content rating `G`, non-personalized ads only.
  - Formats: an adaptive banner at the bottom of every screen (on wide screens, the width of the content column, not the whole screen), with safe spacing from controls so it cannot be tapped by mistake; plus an OPTIONAL rewarded ad that the user chooses to watch for a clear in-app reward. If the per-app prompt does not define the reward, choose one that fits the app and justify it in the final report. Rewarded ads are never required to progress. No interstitial ads.
  - No ads during the first complete session. Ads start from the second session onward.
  - Ads never cover content or controls and are clearly distinguishable from app content.
  - Offline or ad load failure: the app works fully, the banner space collapses (no gap, no error message), and the rewarded button is disabled with a short hint.
  - Use Google's official TEST app ID and ad unit IDs during development. Keep the real IDs in one place with a clear placeholder. The user will create the AdMob account later: give step-by-step instructions to create it, register the app, and replace the IDs.
  - Handle user consent with Google's UMP SDK where AdMob requires it.
  - `app-ads.txt`: prepare the file. It is hosted at the root of the user's GitHub Pages site (`<username>.github.io`), the same site that hosts the privacy policies. The developer website in Play Console must be that URL.
- Remove ads: a one-time, non-consumable purchase via Google Play Billing (latest stable). It removes banners; rewarded ads stay available as an option. Suggested price in the guide: 9.99 USD with Play's automatic local pricing. Family Library sharing: off.
  - Purchases are restored automatically on reinstall or a new phone, and via the "Restore purchase" button.
  - The purchase state is checked on every launch: after a refund or revocation, ads return automatically.
  - Pending purchases (e.g. cash payment at a store) show a "processing" message and activate automatically when payment completes (tested).
  - Creating the product in Play Console and the merchant account are user steps: list them.
- In-App Review: request the official Google review dialog after a positive moment, never in the first session: a win or achievement in games; a meaningful accomplishment in productivity apps (e.g. 10 completed tasks or a 7-day streak). Let Google's quota decide whether it shows.
- In-App Updates: flexible update flow (download in background, then prompt to restart). Never force updates.
- Android Auto Backup: enabled, so the user's settings, progress, and purchase state return on a new phone. Exclude Google sign-in/Drive tokens from backup.
- The privacy policy and the Data safety answers must honestly disclose what AdMob collects and shares, and explain that synced data goes directly to the user's own Google Drive and is not collected by the developer.

### 12a. Offline-first and sync
- Every app works fully offline. Sync is OPTIONAL, turned on in Settings, and never required.
- Storage: the user's own Google Drive (hidden app data folder) via Google Sign-In and the Drive API. One Google Cloud project with an OAuth consent screen per app: the user creates it with Claude's copy-ready steps (listed in the final report).
- Families Policy: before shipping sync, verify that Google sign-in is compliant for the app's target audience. Sync is omitted in apps designed for young children (section 8). If compliance is unclear for any app, omit sync and report why.
- What syncs: user data and settings. Purchase state is never synced through Drive (Play restores it).
- When: after every change (debounced) and on app open, via WorkManager with a network constraint. No other background work.
- Conflicts: last write wins per record, using `updatedAt` in UTC.
- Deletes: tombstones (soft delete) until all devices have seen them, purged after 30 days.
- Format: the sync file carries a format version. Newer formats stay backward compatible; an older app version that meets a newer format asks the user to update instead of corrupting data (tested).
- Drive keeps the latest copy plus the 3 previous ones, compressed, for recovery.
- Status: shown in Settings only ("Last sync: 5 minutes ago", errors with a fix action).
- Access revoked from the Google account: sync stops quietly, local data stays intact, and Settings shows a message with a reconnect button.
- Phone or Drive storage full: a clear message, no data loss. All writes are atomic (all or nothing).
- Tests use a fake Drive that simulates conflicts, being offline, full storage, and revoked access. Before production, the user runs one manual sync test with a real account (steps in the release guide).

### 12b. Reliability and local diagnostics
- No crash-reporting SDK. Monitoring relies on Play Console Android vitals plus a local crash log.
- Local crash log: technical data only (stack trace, app version, device model, API level) plus the last screens visited before the crash. Never any text the user wrote. Keep the last 5 crashes.
- The user can send it two ways, always by their own choice: as an attachment in "Contact us", and through a calm message on the next launch after a crash that offers to send the report.
- Safe mode: after 2 consecutive crashes at startup, the app temporarily disables ads and sync and opens the home screen.
- Database corruption: restore from the latest Drive copy, otherwise from a daily local backup, otherwise start fresh with a friendly message. Never crash.
- No ANR sources: no database, file, or network work on the main thread (StrictMode in debug + Konsist test).

### 12c. Notifications and reminders (only when the per-app prompt asks for them)
- Ask for the notification permission (Android 13+) at the first moment it is needed (e.g. the first reminder the user sets), after a rationale card where Oz explains why. Never at first launch.
- Exact reminders: `SCHEDULE_EXACT_ALARM`. If not granted, fall back to inexact reminders and show a hint in Settings.
- Reminders are rescheduled after a reboot, an app update, and a time or time-zone change, verified by an automated test (e.g. sending `BOOT_COMPLETED` via adb).
- Any permission the user denies permanently: the feature that needs it is hidden. No repeated asking.

## 13. Repository, git and CI/CD
- One new, empty repository per app, plus the one central `mmlab-brand` repository (section 8). Work on a branch per task; never push to `main` directly.
- The FIRST commit is `.gitignore`, and it must already ignore: `*.jks`, `*.keystore`, `keystore/`, `.env`, `.env.*` (except `.env.example`), `local.properties`, `build/`, `.gradle/`, `*.apk`, `*.aab`, `*.idsig`.
- Small commits, one logical step each. Commit messages in Arabic, short and clear, starting with a type: "ميزة:", "إصلاح:", "تحسين:", "اختبار:", "توثيق:", "بناء:". Release notes for internal testing are generated from them.
- `main` is protected: merging requires all CI checks to pass. Give the user copy-ready steps to enable branch protection.
- GitHub Actions on every push and PR: build the debug app, unit tests, Lint, Detekt, ktlint/Spotless, Konsist, Kover thresholds, Pitest, Roborazzi verification, OWASP Dependency-Check, gitleaks, store text and image checks (section 17), and instrumented tests on one emulator (API 36).
- GitHub Actions on every merge into `main`: build the signed release AAB, set `versionCode` from the CI run number, and upload it to the Play internal testing track with Gradle Play Publisher, together with everything in `store/` (listing texts, screenshots, icon, feature graphic, release notes). Promotion to closed testing and production stays manual in Play Console.
  - If the AdMob IDs are still Google's test IDs, the upload continues with a clear warning in the workflow summary.
  - If the upload fails: a GitHub notification email plus a short message in Slack `#android-apps` with the reason.
- Dependency updates: Dependabot opens a PR for every stable update; it must pass all CI checks before the user merges it.
- Before opening the PR: do a full self-review of the code for logic bugs, edge cases, and violations of this file, and fix what you find.
- When everything passes, push and open a Pull Request into `main` with an Arabic summary of what was built, the pillar table (section 18), before/after screenshots of changed screens, and the APK size difference from the previous version. Do not merge it; the user merges.

## 14. Signing (security — strict)
- Create a NEW upload keystore for each app with `keytool`: PKCS12, RSA 2048, validity 10000 days, alias `upload`.
- Generate the password yourself with a cryptographically secure generator (e.g. Python `secrets`). Never invent a weak one.
- Store the password and the absolute keystore path in `.env` (`chmod 600`). Gradle reads signing values from environment variables. Provide a `.env.example` with placeholders.
- For CI publishing, the keystore (base64), its password, the Play service account JSON, and the Slack webhook URL live ONLY in GitHub encrypted Actions secrets. Give the user copy-ready `gh secret set` commands that read the values from `.env` and the files on disk; never paste a value into a command, chat, or file.
- NEVER print the password or any secret in chat, logs, commit messages, PRs, Slack, workflow output, or any file other than `.env`.
- NEVER commit the keystore, `.env`, or the service account JSON. Verify with `git status` / `git check-ignore` before every commit.
- Tell the user exactly where the keystore and `.env` are saved so they can back them up.

## 15. Verification (all must pass before declaring done)
1. Unit tests: all pass. Coverage (Kover): domain ≥ 80%, data ≥ 70%, native code ≥ 80% (via its own tooling, e.g. `cargo test`, plus Kotlin tests through JNI). Mutation testing (Pitest) on the domain layer: kill rate ≥ 60%. Report every number.
2. Integration tests: real Room database + repository + ViewModel together for the main flows. Room migration tests from every previous schema version (export schemas). Sync tests with the fake Drive (section 12a).
3. Compose UI tests for the main flows, with automated accessibility checks enabled: all pass. TalkBack order checked in RTL and LTR.
4. Roborazzi screenshot tests for every screen in Arabic/English × light/dark (both dark styles), plus 200% font scale and the wide (tablet) layout: reference images recorded and verified.
5. Android Lint: zero errors. Detekt, ktlint, Konsist: pass. The color-contrast unit test (section 8), including color-blind simulations, passes. The strings test (section 6) passes.
6. Security tests: no secrets or test credentials in the release APK; only justified components exported; no user content in logs or the crash log; cleartext traffic blocked. OWASP Dependency-Check with no high/critical issues; gitleaks clean.
7. Build the signed release AAB and APK, with a Baseline Profile generated and included.
8. Performance (Macrobenchmark, failing on these limits):
   - cold start to first frame < 1 s on API 36 and < 2 s on API 24;
   - janky frames < 5% while scrolling and during animations;
   - memory ≤ 250 MB PSS on the main screens (`dumpsys meminfo`);
   - 10,000 generated records: lists, search, and sync stay smooth (use Paging and database indexes where needed);
   - battery: no background work without a reason and no held wakelocks (`dumpsys batterystats`, `dumpsys jobscheduler`).
9. Install the APK via `adb` on emulators API 24, 29, 33, and 36, plus a tablet emulator, and on each:
   - exercise every main screen in portrait and landscape, in multi-window, and (on the tablet) resizing; check `logcat` for crashes or ANRs;
   - confirm test ads load (banner and rewarded), and the billing flow opens without crashing;
   - process death: background the app, kill it (`adb shell am kill`), return, and confirm the user is back in the same place with nothing lost;
   - stress test: `adb shell monkey -p <package> --throttle 50 -s <seed> 10000` with zero crashes;
   - reminders (if any) survive a reboot broadcast and a time-zone change.
10. Debug build checks: no StrictMode violations and no LeakCanary leaks in the main flows.
11. Google Play checks, with results shown:
    - `apksigner verify` on the APK.
    - targetSdk, minSdk, versionCode, versionName (`aapt2 dump badging` / `bundletool dump manifest`).
    - Final permissions list (confirm `AD_ID` is absent).
    - 16KB page-size: `zipalign -c -P 16 -v 4` on the APK, and ELF `p_align >= 16384` for every `.so` in every ABI.
    - Large-screen Tier 2 checklist, item by item.
12. Arabic (RTL) and English, light and dark: check every screen, with screenshots. Confirm Latin digits, correct plurals, and Gregorian + Hijri dates in Arabic.
- If a check cannot run in this session (e.g. an emulator will not start), add it to the GitHub Actions workflow, run it there, and wait for its result before declaring done. Only if it cannot run there either, say so plainly and explain why.
- Never declare the task done while any check fails.

## 16. Versioning
- First release: `versionCode 1`, `versionName "1.0.0"`.
- `versionCode` is set automatically from the CI run number for every upload; locally it is read from the same source. `versionName`: bug fix → patch (1.0.1), new feature → minor (1.1.0), major change → major (2.0.0), set by Claude in the PR.
- Every production release gets release notes in Arabic and English: `store/<lang>/release_notes.txt` (≤500 chars), and an entry in `CHANGELOG.md`.

## 17. Store deliverables (default: full)
- Developer name everywhere in the store: Mecha Maker Lab. Store listing languages: Arabic and English only. Countries: all.
- `store/ar/` and `store/en/`: `title.txt` (≤30 chars), `short_description.txt` (≤80), `full_description.txt` (≤4000). Report the actual character counts. CI fails if a limit is exceeded or an image has the wrong size.
- `store/<lang>/keywords.txt`: the main search keywords per language, used naturally in the title and descriptions. No keyword stuffing (Play policy).
- Tone matches the app type: challenge and excitement for games, calm and clear for utility apps. No false or exaggerated claims (Play policy).
- `store/icon_512.png` (512×512) and `store/feature_graphic_1024x500.png`.
- Screenshots per language, REAL captures from the running app, placed in a branded frame in the app's colors with a short marketing caption in that language. The app UI inside must be unedited:
  - at least 4 phone screenshots in `store/<lang>/screenshots/phone/`;
  - 4 for 7-inch tablets in `store/<lang>/screenshots/tablet7/`;
  - 4 for 10-inch tablets in `store/<lang>/screenshots/tablet10/`.
  - When a task changes a screen shown in the store, recapture and reframe that screenshot in the same task.
- `store/experiments/`: an alternative short description per language and an alternative icon, ready for a store listing experiment (A/B test).
- Privacy policy: `privacy_policy.md` in Arabic and English (with a placeholder for the contact email), plus a ready page `docs/privacy/<appname>/index.html` for the user's GitHub Pages site (`<username>.github.io`). Give copy-ready steps to add it there and get the public URL.
- `store/play_console_answers.md` with suggested, honest answers for: Data safety (including AdMob, Play Billing, and Drive sync to the user's own account), content rating questionnaire (IARC), target audience and content, ads declaration, in-app purchases, and the suggested store category and tags with the reason for each.
- `store/release_guide.md` (Arabic, step by step):
  - Release path: internal testing (automatic from CI, the user's own phone) → closed testing → production.
  - Closed testing: the user has a PERSONAL Play developer account, so new apps need at least 12 opted-in testers for 14 continuous days before production access. Include a ready invitation message for testers in Arabic and English.
  - Updates: staged rollout 20% → 100%, and how to halt a rollout.
  - Hotfix: halt the rollout, fix on a branch, ship a patch version, and what to copy and send to Claude.
  - How to read the pre-launch report and Android vitals (crash/ANR thresholds that hurt store visibility), and what to copy and send to Claude for fixes.
  - How to upload `mapping.txt` if Play Console asks for it.
  - The manual sync test with a real Google account before production.

## 18. Final report (only these items)
1. AAB and APK paths, and the `mapping.txt` path.
2. targetSdk and the 16KB check result.
3. Permissions list, each with its reason, and the exported components with their reasons.
4. Verification numbers: coverage per layer, mutation kill rate, cold start (API 36 and 24), janky frames, memory, monkey result, APK size.
5. Paths of the `store/` folder, `privacy_policy.md`, the privacy page, `app-ads.txt`, `play_console_answers.md`, and `release_guide.md`.
6. Paths of the keystore and `.env` (for backup).
7. Pull Request link.
8. The chosen accent color (light and dark values) and the identity checklist from section 8.
9. Remaining steps for the user (AdMob account and real IDs, app-ads.txt, privacy URL, contact email, developer page URL, merchant account and remove-ads product, Google Cloud project and OAuth consent screen for sync, GitHub secrets and branch protection, internal and closed testing, Play Console), copy-ready.
10. The pillar table: one row per pillar (section 0) with columns: pillar | target | result | pass/fail.

## 19. Slack summary
- When done, if Slack is connected to the session, post a short Arabic summary to `#android-apps`: what was built, verification results, the PR link, and what remains.
- Never include passwords, `.env` contents, keystore details beyond its file name, or any personal information.
