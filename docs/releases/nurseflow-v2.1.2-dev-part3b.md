# NurseFlow 2.1.2 — Part 3B

Development pre-release for Android 7.0 and later. Version code 5.

### Changes

- Home, Records and reports count the full duration of an overtime entry in the roster period containing its logged start date. An eight-hour entry crossing midnight on the last day of the period now counts as eight hours.
- SmartScan recognizes combined codes such as `EN`, `E/N`, `E+N` and `FD+N` and preserves their recorded shift times. The review grid supports manual row alignment, confirmed aliases and reusable crop layouts. Uncertain cells require confirmation and replacing an existing duty requires approval.
- Gemini assistance uses a user-supplied Android Keystore-protected credential, a selectable supported model, a cropped preview and explicit consent. Cloud suggestions require confirmation.
- Personal calendar duties can be moved, copied or swapped transactionally and undone. Holiday markings remain tied to their dates.
- Collapsing headers, connected settings and a sliding tab indicator refine the existing Self-managed destinations.

### Known limitations

Handwriting accuracy is unmeasured. Crossed-out and ambiguous cells still require manual review. Native PDF text extraction is available on Android 15 and later when the PDF contains usable text. Older Android versions and scanned PDFs use on-device raster recognition.

Theme transitions, animations, haptics, calendar dragging, on-device recognition and live Gemini requests still need physical-device validation. Work-managed authorization and official roster changes follow the existing connected workflow.
