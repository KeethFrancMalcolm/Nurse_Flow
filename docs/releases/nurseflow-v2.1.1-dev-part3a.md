# NurseFlow 2.1.1 — Part 3A

### Changes

- Includes the Part 2 Self-managed appearance, calendar, overtime, profile and offline SmartScan improvements.
- Improves small duty-label contrast and pauses dashboard refreshes when the activity stops.
- Bounds scanner allocations, refuses over-limit PDFs before partial import, and requires consent for the legacy cloud scanner. Missing dates and unknown codes stay out of cloud scan results.
- Protects official schedules until approval, rejects incomplete peer swaps, checks membership revocation, and updates configured leave balances in a transaction.

### Known limitations

- Device interaction quality, on-device OCR accuracy on representative printed and handwritten rosters, and live Sri Lankan holiday refresh still require qualification.
- Independent team administration, invitations, fully team-scoped authorization and end-to-end publication and approval workflows remain release blockers for Work-managed use. This development release preserves the legacy connected route for approved testing.
