## Summary

Describe what this pull request changes and why.

## Linked Issue

Closes #(issue number)

- [ ] I claimed this issue and the maintainer assigned or confirmed it before I started work (see [CONTRIBUTING.md](../CONTRIBUTING.md#claiming-an-issue)).
- [ ] This pull request is focused on the linked issue, with no unrelated changes.

## Type of Change

- [ ] Bug fix
- [ ] New feature
- [ ] UI / UX improvement
- [ ] Documentation update
- [ ] Translation update (English / Hindi / Marathi / Gujarati / Tamil / Chinese)
- [ ] Tests / Refactoring

## Changes Made

-
-

## Translation Checklist

Tick the items that apply, or mark this section "Not applicable" if the change adds or alters no user-visible text.

- [ ] Every new or changed string or plural is present in English (`values/strings.xml`) and all localized files (`values-hi`, `values-mr`, `values-gu`, `values-ta`, `values-zh-rCN`).
- [ ] No user-visible text is hardcoded in Java code or XML layouts.
- [ ] Placeholders and format arguments (for example, `%1$s`), plurals, and escaping are preserved across all locales.
- [ ] Removed strings have been removed from all locale files.
- [ ] I checked the affected screens for missing text, truncation, and layout problems.
- [ ] Any wording I am unsure about is noted below for native-speaker review.

Translation notes:

## Testing

- [ ] `./gradlew testDebugUnitTest` passes
- [ ] `./gradlew lintDebug` passes with 0 errors and 0 warnings
- [ ] `./gradlew assembleDebug` builds cleanly
- [ ] Manual testing described below

Manual testing:

## Screenshots / Screen Recordings

Add before-and-after screenshots or a short screen recording for UI changes. Write "Not applicable" if there is no visual change.

## Checklist

- [ ] I have read and followed [CONTRIBUTING.md](../CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](../CODE_OF_CONDUCT.md).
- [ ] No hardcoded emojis or legacy `@android:drawable/` assets were introduced.
- [ ] Schema exports (`app/schemas/`), version metadata (`CITATION.cff`), and SHA-pinned workflow refs (`.github/workflows/`) were updated if touched.
- [ ] Documentation was updated where the change affects behaviour, setup, or usage.
