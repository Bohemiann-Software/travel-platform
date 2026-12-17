# Token Usage Report: Anıl Tevek (Booking & Payment)

Tool: Tokscale 4.21.0 (`--offline`, local Claude Code logs) plus per-message aggregation from the session logs (`.jsonl`).
Dates are in Turkey time (UTC+3). No data was sent to any external service.

## Tokens by commit

Each row is the `Token-Usage:` line of a commit: the tokens used since the previous commit (a delta, not a running total), so the rows can be added up. The first two rows come from sessions before this rule and are whole-session figures. 

| Commit | Date | Work | Input | Output | Cache write | Cache read | Total |
|---|---|---|---|---|---|---|---|
| — | 31 Oct | Repository setup, iyzico signature layer (`7540779` and earlier), `.env`, Maven wrapper investigation (session `e3594fff`, no per-commit line yet) | 272 | 52,882 | 205,655 | 20,747,645 | 21,006,454 |
| `0022611` | 7 Nov 13:46 | Token usage report: preparation session `9b4005d4` (tooling research, report setup, reading, start of brainstorming). Final session figures; the commit line itself showed 4,236,077 "so far" | 228 | 44,933 | 128,585 | 9,652,186 | 9,825,932 |
| `ad06aae` | 07 Nov 16:26 | feat(backend): add booking status enums and transition rules | 132 | 51,338 | 240,741 | 4,884,803 | 5,177,014 |
| `8e3da9f` | 07 Nov 17:10 | feat(backend): add booking entity, repository and V2 migration | 90 | 28,572 | 33,634 | 5,976,093 | 6,038,389 |
| `97ea0c3` | 07 Nov 18:03 | feat(backend): add booking transitioner tests (red) | 16 | 2,179 | 2,837 | 1,009,202 | 1,014,234 |
| `1985501` | 07 Nov 18:34 | feat(backend): add booking transitioner and invalid state exception | 78 | 19,091 | 22,277 | 5,123,936 | 5,165,382 |
| `ec0895f` | 07 Nov 20:41 | feat(backend): add booking service, number generator and request validation tests (red) | 98 | 36,926 | 96,306 | 8,748,478 | 8,881,808 |
| `a20f98e` | 09 Nov 13:21 | feat(backend): add booking service, number generator and request DTOs | 32 | 15,722 | 210,634 | 1,708,465 | 1,934,853 |
| `c301857` | 10 Nov 21:07 | feat(backend): add booking cancel, confirm and scheduled transition tests (red) | 24 | 7,888 | 206,794 | 1,384,406 | 1,599,112 |
| `aa6e822` | 10 Nov 21:07 | feat(backend): add booking cancel, confirm and scheduled transitions | 14 | 4,930 | 7,508 | 778,353 | 790,805 |
| `0611e05` | 18 Nov | feat(backend): add booking controller tests (red) | 26 | 7,976 | 136,200 | 1,728,857 | 1,873,059 |
| `fb3256b` | 18 Nov | feat(backend): add booking controller and 409 mapping | 16 | 4,124 | 6,424 | 1,087,467 | 1,098,031 |
| `bcfb09b` | 18 Nov | feat(backend): add dev stub user and booking API integration tests (red) | 22 | 7,352 | 11,407 | 1,511,591 | 1,530,372 |
| `d3830b4` | 18 Nov | feat(backend): add dev stub user for booking API | 14 | 4,291 | 5,519 | 989,746 | 999,570 |
| `44e6857` | 18 Nov | feat(backend): add booking scheduler tests (red) | 16 | 3,455 | 5,432 | 1,222,846 | 1,231,749 |
| `eeb1a35` | 18 Nov | feat(backend): add booking scheduler | 14 | 3,172 | 4,073 | 1,042,995 | 1,050,254 |
| `dc2398b` | 18 Nov | fix(backend): address booking code review findings | 60 | 31,567 | 50,513 | 5,241,216 | 5,323,356 |
| `847bc44` | 04 Dec | Merge branch 'main' into feat/backend/d-06-booking-api | 40 | 10,337 | 475,658 | 4,605,507 | 5,091,542 |
| `e2b38b4` | 07 Dec | chore(backend): merge main into booking api branch | 32 | 8,759 | 357,813 | 2,910,121 | 3,276,725 |
| `f9186ea` | 07 Dec | feat(backend): identify booking users from the JWT token | 50 | 19,739 | 44,900 | 3,391,758 | 3,456,447 |
| `78ce050` | 07 Dec | feat(backend): add booking table constraints from ER v1.3 | 60 | 14,568 | 20,901 | 3,837,553 | 3,873,082 |
| `feb5886` | 07 Dec | fix(backend): address booking task review findings | 268 | 61,655 | 107,193 | 23,856,344 | 24,025,460 |
| `7fa8c14` | 07 Dec | feat(backend): take booking prices from a price provider | 70 | 21,593 | 34,969 | 7,608,907 | 7,665,539 |
| `99c3149` | 09 Dec | feat(backend): add payments table and payment entity | 268 | 80,600 | 537,320 | 19,679,192 | 20,297,380 |
| `9267318` | 09 Dec | feat(backend): add payment gateway contract and mock gateway | 40 | 18,659 | 25,662 | 4,054,925 | 4,099,286 |
| `bf9b341` | 10 Dec | feat(backend): add iyzico checkout form gateway | 26 | 19,397 | 263,671 | 2,835,493 | 3,118,587 |
| `7a827cd` | 10 Dec | fix(backend): accept long provider offer ids | 260 | 63,125 | 270,713 | 19,723,560 | 20,057,658 |
| **Total** | | | 2,266 | 644,830 | 3,513,339 | 165,341,645 | **169,502,080** |

## Notes

- Most of every total is cache reads: each reply re-reads the whole conversation so far. Output and cache write (newly cached context) show the real workload better.
- Claude Haiku sub-task logs of the 31 October session (about 139 thousand tokens) could not be split by day and are not included.
- Cost is not reported: the pricing for the newer models is not in the offline cache.
- After each commit, a row is added here from that commit's `Token-Usage:` line.
