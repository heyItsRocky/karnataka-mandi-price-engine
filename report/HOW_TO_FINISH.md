# How to finish the report

`Report_Draft.md` is structurally complete. The data-dependent sections were filled from
the real-data run on 12 December 2026, and the college front matter (Certificate,
Acknowledgement, Table of Contents) was added on 14 December 2026; only the two USNs
remain, and those live in the title block and the certificate table.
Nothing synthetic was carried into it.

## 1. Where the numbers came from

The results come from a real run against the frozen Karnataka database:

```bash
./run.sh --demo --mandi-db agmarknet/karnataka.db \
  --demo-crop "Alasande Gram" --demo-market "APMC Hubballi" \
  | tee output/demo_runs/demo_real_$(date +%F).txt
```

Re-run only if the database changes; the dataset is frozen for the presentation.

## 2. What was filled (for reference)

**Title block** — course, institution, department, names, guide and academic year are
filled; only the two USNs remain.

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

Verified 14 December 2026 (all but the first box are now done):

- [ ] `grep -n "FILL IN" report/Report_Draft.md` shows only USN placeholders (3 lines:
      title block + the two certificate rows) — **the only remaining item**
- [x] No dataset number in the report came from `data/testdata/` — the single `testdata`
      mention (Appendix C, gap/overlap row) is explicitly labelled behaviour evidence for
      a feature that needs a second source, not a result number
- [x] The report says honestly which sources were and were not verified — §2.1 "Actually
      used" / "Investigated but unavailable" (CEDA mirror, data.gov.in API 403)
- [x] The metrics table shows a test-point count and a test week range, not just MAE — §6.5
- [x] The report states that a forecast is an estimate, not a trading recommendation
- [x] Appendix C matches the actual acceptance checklist in the blueprint — 27 items in
      both, counted 14 December 2026

## 4. Converting to PDF or DOCX

**pandoc 3.14 is installed** at `~/.local/bin/pandoc` (standalone binary, no system
packages needed — installed 06 Dec 2026 after the pacman mirror proved broken).

```fish
# DOCX (no TeX required) — verified working:
# the Lua filter starts Certificate / Acknowledgement / Contents / Abstract on a new page.
pandoc report/Report_Draft.md --lua-filter report/pagebreaks.lua -o report/Report_Draft.docx

# PDF — verified working (typst 0.15.1, installed 14 Dec 2026 under ~/.local/opt):
pandoc report/Report_Draft.md --lua-filter report/pagebreaks.lua --pdf-engine=typst \
  -o report/Report_Draft.pdf

# Fallback if typst is missing: open the DOCX in Google Docs → File → Download → PDF.
```

Both conversions were verified on 14 December 2026: the DOCX and the 44-page PDF both
contain the Certificate, Acknowledgement, Table of Contents, Abstract and every section
through Appendix C.

Check with your college which format is required before spending time on conversion.

## 5. Keep the draft separate

Do not submit `Report_Draft.md` itself. Once every placeholder is filled, rename it to
`Report_Final.md` (or export straight to PDF/DOCX) so the working draft and the submitted
version are visibly different files.
