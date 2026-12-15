'use strict';

const state = {
  offset: 0,
  limit: 50,
  total: 0,
  q: '',
  district: '',
  crop: '',
  ready: false,
};

document.addEventListener('DOMContentLoaded', boot);

async function boot() {
  try {
    const [meta, districts, commodities] = await Promise.all([
      MP.getJson('/api/meta'),
      MP.getJson('/api/districts'),
      MP.getJson('/api/commodities'),
    ]);

    document.getElementById('snapshot-badge').textContent =
      `Snapshot ${meta.dateTo} · ${MP.fmt0.format(meta.rows)} rows`;
    document.getElementById('footer-date').textContent = meta.dateTo;

    fillSelect('district', districts.map((row) => row.district), 'All districts');
    fillSelect('crop', commodities.map((row) => row.crop), 'All commodities');

    state.q = MP.query('q') || '';
    state.district = MP.query('district') || '';
    state.crop = MP.query('crop') || '';
    state.ready = MP.query('ready') === 'true';

    document.getElementById('q').value = state.q;
    document.getElementById('district').value = state.district;
    document.getElementById('crop').value = state.crop;
    document.getElementById('ready').checked = state.ready;

    wire();
    await load();
  } catch (error) {
    MP.showError(error);
  }
}

function fillSelect(id, values, placeholder) {
  const select = document.getElementById(id);
  const first = select.options[0];
  first.textContent = placeholder;
  select.innerHTML = '';
  select.appendChild(first);
  values.forEach((value) => {
    const option = document.createElement('option');
    option.value = value;
    option.textContent = value;
    select.appendChild(option);
  });
}

function wire() {
  const search = document.getElementById('q');
  search.addEventListener('input', MP.debounce(() => {
    state.q = search.value.trim();
    resetAndLoad();
  }, 250));

  document.getElementById('district').addEventListener('change', (event) => {
    state.district = event.target.value;
    resetAndLoad();
  });
  document.getElementById('crop').addEventListener('change', (event) => {
    state.crop = event.target.value;
    resetAndLoad();
  });
  document.getElementById('ready').addEventListener('change', (event) => {
    state.ready = event.target.checked;
    resetAndLoad();
  });

  document.getElementById('prev').addEventListener('click', () => {
    state.offset = Math.max(0, state.offset - state.limit);
    load().catch(MP.showError);
  });
  document.getElementById('next').addEventListener('click', () => {
    state.offset += state.limit;
    load().catch(MP.showError);
  });
}

function resetAndLoad() {
  state.offset = 0;
  load().catch(MP.showError);
}

async function load() {
  const params = new URLSearchParams();
  if (state.q) params.set('q', state.q);
  if (state.district) params.set('district', state.district);
  if (state.crop) params.set('crop', state.crop);
  if (state.ready) params.set('ready', 'true');
  params.set('limit', String(state.limit));
  params.set('offset', String(state.offset));

  const data = await MP.getJson(`/api/series?${params.toString()}`);
  state.total = data.total;
  if (state.offset >= data.total && data.total > 0) {
    state.offset = Math.max(0, data.total - state.limit);
    return load();
  }

  renderRows(data.series);
  renderPager(data);
  syncUrl();
}

function renderRows(rows) {
  const body = document.querySelector('#results tbody');
  if (!rows.length) {
    body.innerHTML = '<tr><td colspan="8" class="empty">No series match these filters.</td></tr>';
    return;
  }
  body.innerHTML = rows.map((row) => `
    <tr>
      <td class="strong">${MP.esc(row.crop)}</td>
      <td>${MP.esc(row.market)}</td>
      <td>${MP.esc(row.district || '—')}</td>
      <td class="muted">${MP.esc(row.variety)}</td>
      <td class="num">${MP.fmt0.format(row.records)}</td>
      <td class="num">${MP.fmt0.format(row.weeks)}</td>
      <td class="nowrap">${MP.esc(row.latest)}</td>
      <td class="num"><a class="link" href="/?id=${encodeURIComponent(row.id)}">Open →</a></td>
    </tr>
  `).join('');
}

function renderPager(data) {
  const shownFrom = data.total === 0 ? 0 : data.offset + 1;
  const shownTo = data.offset + data.limit;
  document.getElementById('result-count').textContent =
    `${MP.fmt0.format(data.total)} series match · showing ${shownFrom}–${shownTo}`;
  document.getElementById('page-info').textContent =
    data.total === 0 ? '' : `${shownFrom}–${shownTo} of ${MP.fmt0.format(data.total)}`;

  document.getElementById('prev').disabled = data.offset <= 0;
  document.getElementById('next').disabled = data.offset + data.limit >= data.total;
}

function syncUrl() {
  const params = new URLSearchParams();
  if (state.q) params.set('q', state.q);
  if (state.district) params.set('district', state.district);
  if (state.crop) params.set('crop', state.crop);
  if (state.ready) params.set('ready', 'true');
  const url = params.toString() ? `${location.pathname}?${params}` : location.pathname;
  window.history.replaceState(null, '', url);
}
