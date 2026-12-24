# Token Usage Report: Deniz Sipahi (Notifications, Admin API & Recommendations)

Source: local session logs of Codex and Claude Code (`.jsonl`), added up per day with a script. Only `travel-platform` sessions are included.
Dates are in Turkey time (UTC+3). No data was sent to any external service.

## Total

| Tool | Period | Input | Output | Cache write | Cache read | Total |
|---|---|---|---|---|---|---|
| Claude Code | 7 – 20 Nov | 260 | 284,093 | 1,249,992 | 35,577,833 | 37,112,178 |
| Codex | 29 Nov – 24 Dec | 6,457,839 | 337,650 | 0 | 150,699,388 | 157,494,877 |
| Claude Code | 22 – 24 Dec | 236 | 177,049 | 1,343,031 | 22,779,522 | 24,299,838 |
| **Total** |  | 6,458,335 | 798,792 | 2,593,023 | 209,056,743 | **218,906,893** |

## Claude Code by day, November

One session (`94c06f66`, model `claude-opus-5-5`), run on the computer itself and not in the development container.

| Date | Work | Input | Output | Cache write | Cache read | Total |
|---|---|---|---|---|---|---|
| 07 Nov | ER diagram (`aabbf66`, `f0fcc96`) | 20 | 10,446 | 80,300 | 615,442 | 706,208 |
| 19 Nov | ER diagram | 44 | 43,867 | 437,915 | 2,739,443 | 3,221,269 |
| 20 Nov | ER diagram, travel style (`dfe8bb1`) | 196 | 229,780 | 731,777 | 32,222,948 | 33,184,701 |
| **Total** |  | 260 | 284,093 | 1,249,992 | 35,577,833 | **37,112,178** |

## Codex by day

Almost all of the work was done in one long chat (`074204e2`), so the rows are days and not sessions. The commits made on a day are noted where there are any. The rows do not overlap and can be added up.

| Date | Work | Input | Output | Cache write | Cache read | Total |
|---|---|---|---|---|---|---|
| 29 Nov | Email notification service and tests (`b16677f`, `3ed6247`) | 197,459 | 30,323 | 0 | 10,310,784 | 10,538,566 |
| 30 Nov | Email notification test fixes and pull request (`f14674b`) | 26,531 | 5,924 | 0 | 3,604,736 | 3,637,191 |
| 04 Dec | Reading review feedback on the email design | 203,548 | 2,682 | 0 | 814,592 | 1,020,822 |
| 05 Dec | Email service refactoring after review (`c096e10`, `9a01fad`) | 239,628 | 8,271 | 0 | 3,572,352 | 3,820,251 |
| 09 Dec | Email address type; start of database backup and restore (`8421a60`) | 712,324 | 37,214 | 0 | 11,497,344 | 12,246,882 |
| 10 Dec | Database backup and restore, activities table (`753d8d3`, `ec78ae9`, `8bd67e0`, `7c78cb2`) | 805,850 | 31,953 | 0 | 19,794,304 | 20,632,107 |
| 12 Dec | Admin API (`eefee34`) | 269,235 | 32,598 | 0 | 9,113,472 | 9,415,305 |
| 14 Dec | Planning of the next work package, development container questions | 351,470 | 13,572 | 0 | 8,795,904 | 9,160,946 |
| 15 Dec | Recommendation system: preference tables and API, ranking engine (`e8b8e40`, `d507da3`, `37097ff`) | 801,352 | 48,619 | 0 | 21,896,864 | 22,746,835 |
| 16 Dec | Booking history, preferences page, recommendation display (`e3ba4d1`, `8826fbf`, `760d1f3`, `885e57e`) | 858,040 | 49,945 | 0 | 27,696,032 | 28,604,017 |
| 17 Dec | Package departure and currency rules, merge conflicts, pull request (`2c563ec`) | 816,721 | 37,735 | 0 | 19,644,108 | 20,498,564 |
| 18 Dec | Short question | 172,287 | 2,651 | 0 | 9,472 | 184,410 |
| 19 Dec | Branch planning | 246,632 | 1,829 | 0 | 1,271,132 | 1,519,593 |
| 20 Dec | ER model v1.4 (`8f0a464`, `3a9e87e`, `1a3dc47`, `c2ae21a`) | 658,186 | 34,110 | 0 | 12,672,404 | 13,364,700 |
| 24 Dec | Token usage question | 98,576 | 224 | 0 | 5,888 | 104,688 |
| **Total** |  | 6,457,839 | 337,650 | 0 | 150,699,388 | **157,494,877** |

## Claude Code by day, December

One session (`055fa27c`, model `claude-opus-5-6`).

| Date | Work | Input | Output | Cache write | Cache read | Total |
|---|---|---|---|---|---|---|
| 22 Dec | Start of the project and recommendation audit | 26 | 19,179 | 173,155 | 1,558,504 | 1,750,864 |
| 23 Dec | Audit, recommendation fix plan and first fixes | 26 | 27,289 | 512,765 | 2,708,570 | 3,248,650 |
| 24 Dec | Recommendation, picture upload, stay date and city fixes, preferences after sign up, merges with main, this report (`73c61ae`, `2e704c9`, `24e89c8`, `8428dc9`) | 184 | 130,581 | 657,111 | 18,512,448 | 19,300,324 |
| **Total** |  | 236 | 177,049 | 1,343,031 | 22,779,522 | **24,299,838** |

## Notes

- Input is the new input only; input that was read from the cache is in its own column.
- Most of the total is cache reads (96%): each reply reads the whole conversation so far again. Input, output and cache write show the real workload better.
- The Codex rows include 47,377,281 tokens of its automatic review sub-sessions (`codex-auto-review`). Codex output includes reasoning tokens.
- The December Claude Code figures were read on 24 December, before the session ended, so its last messages are missing.
- Repeated log lines of one reply are counted once.
- The oldest log found is from 7 November. Claude Code deletes old logs, so earlier use may be missing. Use in a browser is not included.
- Cost is not reported.
