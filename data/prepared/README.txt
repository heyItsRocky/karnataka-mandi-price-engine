Put one prepared CSV per source in this folder.

Every file here is treated as source type OFFICIAL_DOWNLOADED, which is correct for a
file downloaded from an official source even if that source publishes daily updates.

Do NOT put synthetic test files here. Test files live in data/testdata/.

Required columns (aliases are accepted, see README.md):
  crop, market, date, min_price, max_price, modal_price

Optional columns:
  source, source_type, district, state, variety, grade, unit
