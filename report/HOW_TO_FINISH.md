# How to finish the report

`Report_Draft.md` is structurally complete. Everything that depends on real data is marked
**FILL IN** — 25 places. Nothing synthetic was carried into it.

## 1. Before you touch the report

The results section must come from a real run. Until a real CSV is in `data/prepared/`,
the report is not submittable, regardless of how complete the prose is.

```bash
# after placing the real file
./run.sh --demo | tee output/demo_runs/demo_real_$(date +%F).txt
```

That single file supplies every number you need.

## 2. Placeholder checklist

**Title block (6)** — course code, institution, department, both names and USNs, guide,
academic year.

**Section 2.1 (3)** — what was actually downloaded and from where; whether a data.gov.in
resource was verified; and the plain statement of which sources were used and which were
investigated but unavailable.

**Section 6.1 (9)** — dataset table: source, file name, retrieval date, records accepted,
rows rejected, first and last observation, the series identity, and the weekly observation
count.

**Section 6.2 (1)** — paste the "Latest available record" block.

**Section 6.3 (1)** — describe the series: length, missing periods, how dense the
reporting is. Include an excerpt of the history table, not the whole thing.

**Section 6.4 (1)** — the gap/overlap verdict if a second comparable source exists.
Otherwise state that only one source was verified and the comparison is not applicable.

**Section 6.5 (1)** — paste the forecast table and the validation table exactly as
printed, then answer the four interpretation questions underneath.

**Section 8 (1)** — how many sources and how many crop–market series were actually
verified.

**Appendix C (1)** — the real-data run checkbox.

Find them all with:

```bash
grep -n "FILL IN" report/Report_Draft.md
```

## 3. Things to check before submitting

- [ ] `grep -c "FILL IN" report/Report_Draft.md` returns **0**
- [ ] No number in the report came from `data/testdata/`
- [ ] The report says honestly which sources were and were not verified
- [ ] The metrics table shows a test-point count and a test week range, not just MAE
- [ ] The report states that a forecast is an estimate, not a trading recommendation
- [ ] Appendix C matches the actual acceptance checklist in the blueprint

## 4. Converting to PDF or DOCX

**pandoc 3.14 is installed** at `~/.local/bin/pandoc` (standalone binary, no system
packages needed — installed 06 Dec 2026 after the pacman mirror proved broken).

```fish
# DOCX (no TeX required) — verified working:
pandoc report/Report_Draft.md -o report/Report.docx

# PDF needs a TeX engine (not installed). Quickest PDF route:
# open the DOCX in Google Docs → File → Download → PDF.
```

Check with your college which format is required before spending time on conversion.

## 5. Keep the draft separate

Do not submit `Report_Draft.md` itself. Once every placeholder is filled, rename it to
`Report_Final.md` (or export straight to PDF/DOCX) so the working draft and the submitted
version are visibly different files.
