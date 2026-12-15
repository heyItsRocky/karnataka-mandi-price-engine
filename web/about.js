'use strict';

document.addEventListener('DOMContentLoaded', boot);

async function boot() {
  try {
    const meta = await MP.getJson('/api/meta');

    document.getElementById('snapshot-badge').textContent =
      `Snapshot ${meta.dateTo} · ${MP.fmt0.format(meta.rows)} rows`;
    document.getElementById('footer-date').textContent = meta.dateTo;

    document.getElementById('provenance').innerHTML = kv([
      ['Source', meta.sources.join(', ')],
      ['Publisher', 'Directorate of Marketing and Inspection (Agmarknet 2.0 API)'],
      ['Coverage', `${meta.dateFrom} → ${meta.dateTo}`],
      ['Prepared rows', MP.fmt0.format(meta.rows)],
      ['Districts', MP.fmt0.format(meta.districts)],
      ['Markets', MP.fmt0.format(meta.markets)],
      ['Commodities', MP.fmt0.format(meta.crops)],
      ['Generated at', meta.generatedAt.replace('T', ' ').slice(0, 19)],
    ]);

    document.getElementById('meta-card').innerHTML = kv([
      ['Series', MP.fmt0.format(meta.series)],
      ['Forecast-ready', MP.fmt0.format(meta.forecastReady)],
      ['Minimum weeks', MP.fmt0.format(meta.minWeeks)],
      ['Rows', MP.fmt0.format(meta.rows)],
      ['Unit', '₹ per quintal (modal price)'],
      ['Mode', 'Read-only'],
    ]);
  } catch (error) {
    MP.showError(error);
  }
}

function kv(rows) {
  return rows.map(([key, value]) => `
    <div><dt>${MP.esc(key)}</dt><dd>${MP.esc(value)}</dd></div>
  `).join('');
}
