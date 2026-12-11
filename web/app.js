'use strict';

const state = {
  meta: null,
  series: [],
  chart: null,
  currentId: null,
};

// Match the console's comma grouping and avoid surprising a reader who compares
// the page with the printed report.
const fmt = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 });
const fmt0 = new Intl.NumberFormat('en-US', { maximumFractionDigits: 0 });

document.addEventListener('DOMContentLoaded', boot);

async function boot() {
  try {
    const [meta, list] = await Promise.all([getJson('/api/meta'), getJson('/api/series')]);
    if (!list.series || list.series.length === 0) {
      throw new Error('No forecast-ready series found. Load the SQLite database with --mandi-db.');
    }
    state.meta = meta;
    state.series = list.series;
    renderMeta(meta);
    renderStats(meta);
    renderDataset(meta);
    fillSeries(list);

    const rawId = new URLSearchParams(location.search).get('id');
    const requested = rawId === null ? Number.NaN : Number(rawId);
    const initial = Number.isInteger(requested) && requested >= 0 ? requested : list.defaultId;
    await selectSeries(initial);
  } catch (error) {
    showError(error);
  }
}

async function selectSeries(id) {
  if (!Number.isInteger(id) || id < 0) {
    return;
  }
  state.currentId = id;
  const url = new URL(location.href);
  url.searchParams.set('id', String(id));
  window.history.replaceState(null, '', url);

  const [historyData, insight] = await Promise.all([
    getJson(`/api/history?id=${encodeURIComponent(id)}`),
    getJson(`/api/insight?id=${encodeURIComponent(id)}`),
  ]);

  renderSeriesMeta(historyData.series);
  renderInsight(insight);
  renderChart(historyData);
  renderWeeks(historyData.weekly);

  const select = document.getElementById('series');
  if (select.value !== String(id)) {
    select.value = String(id);
  }
}

async function getJson(url) {
  const response = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!response.ok) {
    let message = `${response.status} ${response.statusText}`;
    try {
      const body = await response.json();
      if (body.error) {
        message = body.error;
      }
    } catch (_) {
      // Keep the HTTP status message.
    }
    throw new Error(message);
  }
  return response.json();
}

function fillSeries(list) {
  const select = document.getElementById('series');
  const ordered = list.series.slice().sort((a, b) => {
    if (a.id === list.defaultId) return -1;
    if (b.id === list.defaultId) return 1;
    return 0;
  });
  select.innerHTML = ordered
    .map((s) => `<option value="${s.id}">${esc(s.crop)} · ${esc(s.market)} (${esc(s.source)})</option>`)
    .join('');
  select.value = String(list.defaultId);
  select.addEventListener('change', () => {
    selectSeries(Number(select.value)).catch(showError);
  });
}

function renderMeta(meta) {
  document.getElementById('snapshot-badge').textContent =
    `Snapshot ${meta.dateTo} · ${fmt0.format(meta.rows)} rows`;
  document.getElementById('footer-date').textContent = meta.dateTo;
}

function renderStats(meta) {
  const items = [
    ['Rows loaded', fmt0.format(meta.rows)],
    ['Districts', fmt0.format(meta.districts)],
    ['Markets', fmt0.format(meta.markets)],
    ['Commodities', fmt0.format(meta.crops)],
  ];
  document.getElementById('stats').innerHTML = items
    .map(([label, value]) => `<div class="stat"><span class="value">${value}</span><span class="label">${label}</span></div>`)
    .join('');
}

function renderDataset(meta) {
  const rows = [
    ['Snapshot', `${meta.dateFrom} → ${meta.dateTo}`],
    ['Rows', fmt0.format(meta.rows)],
    ['Districts', fmt0.format(meta.districts)],
    ['Markets', fmt0.format(meta.markets)],
    ['Commodities', fmt0.format(meta.crops)],
    ['Series', fmt0.format(meta.series)],
    ['Forecast-ready', fmt0.format(meta.forecastReady)],
    ['Source', meta.sources.join(', ')],
  ];
  document.getElementById('dataset-card').innerHTML = rows
    .map(([key, value]) => `<div><dt>${esc(key)}</dt><dd>${esc(value)}</dd></div>`)
    .join('');
}

function renderSeriesMeta(series) {
  document.getElementById('series-meta').textContent =
    `${fmt0.format(series.records)} daily observations · ${series.weeks} ISO weeks · `
    + `${series.variety} / ${series.grade} · ${series.unit}`;
}

function renderInsight(insight) {
  renderLatest(insight.latest);
  renderMovement(insight.movement);
  renderForecast(insight);
  renderValidation(insight);
  renderProjectionBanner(insight.forecast);
}

function renderLatest(latest) {
  const ageClass = latest.ageDays > 30 ? 'warn' : 'ok';
  const ageText = latest.ageDays === 1 ? '1 day old' : `${latest.ageDays} days old`;
  document.getElementById('latest-card').innerHTML = `
    <p class="eyebrow">Latest observation</p>
    <p class="price">${money(latest.modal)}<span class="unit">/${esc(unitShort(latest.unit))}</span></p>
    <p class="muted small">${dateLong(latest.date)} · <span class="age ${ageClass}">${ageText}</span></p>
    <div class="range-bar" title="Minimum and maximum price on the observation date">
      <span>${money(latest.min)}</span>
      <span class="range-line"></span>
      <span>${money(latest.max)}</span>
    </div>
    <p class="muted small">Min – max on the observation date</p>
    <hr>
    <p class="strong">${esc(latest.market)}</p>
    <p class="muted small">${esc([latest.district, latest.state].filter(Boolean).join(', '))}</p>
    <p class="muted small">${esc(latest.variety)} · ${esc(latest.grade)}</p>
  `;
}

function renderMovement(movement) {
  const card = document.getElementById('movement-card');
  if (!movement) {
    card.innerHTML = `
      <p class="eyebrow">Week over week</p>
      <p class="empty">Not available. The two latest complete weeks are not calendar-adjacent, so no movement is reported.</p>
    `;
    return;
  }
  const direction = movement.direction === 'INCREASED'
    ? 'up'
    : movement.direction === 'DECREASED' ? 'down' : 'flat';
  const arrow = direction === 'up' ? '↑' : direction === 'down' ? '↓' : '→';
  const sign = movement.absolute > 0 ? '+' : '';
  card.innerHTML = `
    <p class="eyebrow">Week over week</p>
    <p class="delta ${direction}">${arrow} ${sign}${money(movement.absolute)} <span>(${pct(movement.percent)})</span></p>
    <p class="muted small">${dateShort(movement.previousWeek)} → ${dateShort(movement.latestWeek)} · mean of completed weeks</p>
    <p class="muted small">Previous ${money(movement.previousMean)} → latest ${money(movement.latestMean)}</p>
  `;
}

function renderForecast(insight) {
  const forecast = insight.forecast;
  const card = document.getElementById('forecast-card');
  if (!forecast.available || forecast.items.length === 0) {
    card.innerHTML = `
      <p class="eyebrow">Forecast</p>
      <p class="empty">Needs at least ${forecast.minWeeks} weekly observations. This series has ${forecast.weeksObserved}.</p>
    `;
    return;
  }

  const best = bestMetric(insight.metrics);
  const bestLabel = best ? best.method : null;
  const rows = forecast.items.map((item) => {
    const isBest = bestLabel !== null && item.method === bestLabel;
    return `<div class="forecast-row ${isBest ? 'best' : ''}">
      <span>${esc(item.method)}${isBest ? ' · best' : ''}</span>
      <strong>${money(item.value)}</strong>
    </div>`;
  }).join('');
  const target = forecast.items[0];

  card.innerHTML = `
    <p class="eyebrow">Forecast</p>
    ${rows}
    <p class="forecast-target">Target week ${dateLong(target.targetMonday)} – ${dateLong(target.targetSunday)}${forecast.historicalProjection ? ' · already in the past' : ''}</p>
  `;
}

function renderValidation(insight) {
  const card = document.getElementById('validation-card');
  const best = bestMetric(insight.metrics);
  if (!best) {
    card.innerHTML = `
      <p class="eyebrow">Validation</p>
      <p class="empty">Not enough observed weeks to run the chronological walk-forward test.</p>
    `;
    return;
  }
  const mape = best.mape == null || Number.isNaN(Number(best.mape))
    ? 'n/a'
    : `${Number(best.mape).toFixed(2)}%`;
  const verdict = best.baseline
    ? 'Naive baseline; no other method had enough test weeks.'
    : `${best.beatsNaive ? 'Beats' : 'Does not beat'} the naive baseline (${money(best.naiveMae)} MAE).`;

  card.innerHTML = `
    <p class="eyebrow">Validation · ${esc(best.method)}</p>
    <div class="metric-grid">
      <div><span>MAE</span><strong>${money(best.mae)}</strong></div>
      <div><span>RMSE</span><strong>${money(best.rmse)}</strong></div>
      <div><span>MAPE</span><strong>${mape}</strong></div>
    </div>
    <p class="muted small">${best.testCount} walk-forward test weeks · ${dateShort(best.testStart)} → ${dateShort(best.testEnd)}</p>
    <p class="verdict ${best.baseline || best.beatsNaive ? 'good' : 'bad'}">${verdict}</p>
  `;
}

function renderProjectionBanner(forecast) {
  const banner = document.getElementById('projection-banner');
  if (forecast.historicalProjection && forecast.items.length > 0) {
    const target = forecast.items[0];
    banner.classList.remove('hidden');
    banner.innerHTML = `<strong>Historical projection.</strong> The target week ${dateLong(target.targetMonday)} – ${dateLong(target.targetSunday)} is already in the past. This is not a current market outlook.`;
  } else {
    banner.classList.add('hidden');
    banner.innerHTML = '';
  }
}

function renderChart(history) {
  const canvas = document.getElementById('price-chart');
  if (typeof Chart === 'undefined') {
    canvas.parentElement.innerHTML = '<p class="empty">The chart library did not load. The API data is still available.</p>';
    return;
  }

  const daily = history.daily.map((row) => ({ x: epoch(row.date), y: row.modal }));
  const weekly = history.weekly.map((row) => ({ x: epoch(row.monday) + 3 * 86400000, y: row.mean }));
  const allX = [...daily, ...weekly].map((point) => point.x);
  const day = 86400000;
  const minX = Math.min(...allX) - 3 * day;
  const maxX = Math.max(...allX) + 3 * day;

  if (state.chart) {
    state.chart.destroy();
    state.chart = null;
  }

  state.chart = new Chart(canvas, {
    type: 'line',
    data: {
      datasets: [
        {
          label: 'Daily modal',
          data: daily,
          parsing: false,
          borderColor: 'rgba(148,163,184,0.55)',
          backgroundColor: 'transparent',
          borderWidth: 1.4,
          pointRadius: 0,
          pointHoverRadius: 3,
          tension: 0.15,
        },
        {
          label: 'Weekly mean',
          data: weekly,
          parsing: false,
          borderColor: '#34d399',
          backgroundColor: 'rgba(52,211,153,0.10)',
          borderWidth: 2.4,
          pointRadius: 2,
          pointHoverRadius: 4,
          tension: 0.25,
          fill: true,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      interaction: { mode: 'nearest', intersect: false },
      plugins: {
        legend: { display: false },
        tooltip: {
          callbacks: {
            title: (items) => (items.length ? dateLong(isoFromEpoch(items[0].parsed.x)) : ''),
            label: (item) => `${item.dataset.label}: ${money(item.parsed.y)}`,
          },
        },
      },
      scales: {
        x: {
          type: 'linear',
          min: minX,
          max: maxX,
          grid: { color: 'rgba(148,163,184,0.07)' },
          ticks: {
            color: '#94a3b8',
            maxTicksLimit: 7,
            callback: (value) => axisDate(isoFromEpoch(value)),
          },
        },
        y: {
          grid: { color: 'rgba(148,163,184,0.07)' },
          ticks: {
            color: '#94a3b8',
            callback: (value) => money(value),
          },
        },
      },
    },
  });
}

function renderWeeks(weeks) {
  const table = document.getElementById('weeks-table');
  if (!weeks.length) {
    table.innerHTML = '<tbody><tr><td colspan="5" class="empty">No weekly observations.</td></tr></tbody>';
    return;
  }
  const rows = weeks.slice(-10).reverse();
  table.innerHTML = `
    <thead><tr><th>Week</th><th>Days</th><th>Mean</th><th>Min</th><th>Max</th></tr></thead>
    <tbody>
      ${rows.map((week) => `<tr>
        <td>${dateShort(week.monday)} – ${dateShort(week.sunday)}</td>
        <td>${week.days}</td>
        <td>${money(week.mean)}</td>
        <td>${money(week.min)}</td>
        <td>${money(week.max)}</td>
      </tr>`).join('')}
    </tbody>
  `;
}

function bestMetric(metrics) {
  const list = metrics || [];
  const candidates = list.filter((metric) => !metric.baseline);
  if (candidates.length === 0) {
    return list[0] || null;
  }
  return candidates.slice().sort((a, b) => a.mae - b.mae)[0];
}

function money(value) {
  if (value == null || Number.isNaN(Number(value))) {
    return '—';
  }
  const number = Number(value);
  return `${number < 0 ? '-₹' : '₹'}${fmt.format(Math.abs(number))}`;
}

function pct(value) {
  if (value == null || Number.isNaN(Number(value))) {
    return 'n/a';
  }
  const number = Number(value);
  return `${number > 0 ? '+' : ''}${number.toFixed(2)}%`;
}

function unitShort(unit) {
  return (unit || '').replace(/^Rs\s*\/\s*/i, '').toLowerCase() || 'unit';
}

function epoch(iso) {
  const [year, month, day] = iso.split('-').map(Number);
  return Date.UTC(year, month - 1, day);
}

function isoFromEpoch(millis) {
  const date = new Date(millis);
  const month = String(date.getUTCMonth() + 1).padStart(2, '0');
  const day = String(date.getUTCDate()).padStart(2, '0');
  return `${date.getUTCFullYear()}-${month}-${day}`;
}

function parseISO(iso) {
  const [year, month, day] = iso.split('-').map(Number);
  return new Date(year, month - 1, day);
}

function dateLong(iso) {
  return parseISO(iso).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
}

function dateShort(iso) {
  return parseISO(iso).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
}

function axisDate(iso) {
  const date = parseISO(iso);
  const month = date.toLocaleDateString('en-IN', { month: 'short' });
  return `${month} '${String(date.getFullYear()).slice(-2)}`;
}

function esc(value) {
  return String(value ?? '').replace(/[&<>"']/g, (character) => ({
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;',
  }[character]));
}

function showError(error) {
  const banner = document.getElementById('error-banner');
  banner.classList.remove('hidden');
  banner.textContent = `Could not load the demo: ${error && error.message ? error.message : error}`;
  const badge = document.getElementById('snapshot-badge');
  if (badge) {
    badge.textContent = 'Data unavailable';
  }
  console.error(error);
}
