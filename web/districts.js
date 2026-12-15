'use strict';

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
    document.getElementById('district-count').textContent =
      `${MP.fmt0.format(districts.length)} districts`;
    document.getElementById('chart-note').textContent =
      `${MP.fmt0.format(meta.rows)} rows · ${MP.fmt0.format(meta.markets)} markets · ${MP.fmt0.format(meta.crops)} commodities`;

    renderChart(districts.slice(0, 12));
    renderDistricts(districts);
    renderCommodities(commodities.slice(0, 15));
  } catch (error) {
    MP.showError(error);
  }
}

function renderChart(rows) {
  const canvas = document.getElementById('district-chart');
  if (!canvas || !window.Chart) {
    return;
  }
  new Chart(canvas, {
    type: 'bar',
    data: {
      labels: rows.map((row) => row.district),
      datasets: [{
        label: 'Stored rows',
        data: rows.map((row) => row.rows),
        backgroundColor: 'rgba(52, 211, 153, 0.55)',
        borderColor: 'rgba(52, 211, 153, 1)',
        borderWidth: 1,
        borderRadius: 5,
      }],
    },
    options: {
      indexAxis: 'y',
      maintainAspectRatio: false,
      plugins: {
        legend: { display: false },
        tooltip: {
          callbacks: {
            label: (item) => `${MP.fmt0.format(item.raw)} rows`,
          },
        },
      },
      scales: {
        x: {
          beginAtZero: true,
          grid: { color: 'rgba(148, 163, 184, 0.12)' },
          ticks: {
            color: '#94a3b8',
            callback: (value) => MP.fmt0.format(value),
          },
        },
        y: {
          grid: { display: false },
          ticks: { color: '#e2e8f0', font: { size: 11 } },
        },
      },
    },
  });
}

function renderDistricts(rows) {
  const body = document.querySelector('#district-table tbody');
  body.innerHTML = rows.map((row) => `
    <tr>
      <td class="strong">${MP.esc(row.district)}</td>
      <td class="num">${MP.fmt0.format(row.rows)}</td>
      <td class="num">${MP.fmt0.format(row.markets)}</td>
      <td class="num">${MP.fmt0.format(row.crops)}</td>
      <td class="num">${MP.fmt0.format(row.series)}</td>
      <td class="num">${MP.fmt0.format(row.forecastReady)}</td>
      <td class="nowrap muted">${MP.esc(row.first || '—')}</td>
      <td class="nowrap muted">${MP.esc(row.last || '—')}</td>
      <td class="num"><a class="link" href="/explore.html?district=${encodeURIComponent(row.district)}">Explore →</a></td>
    </tr>
  `).join('');
}

function renderCommodities(rows) {
  const body = document.querySelector('#commodity-table tbody');
  body.innerHTML = rows.map((row) => `
    <tr>
      <td class="strong">${MP.esc(row.crop)}</td>
      <td class="num">${MP.fmt0.format(row.rows)}</td>
      <td class="num">${MP.fmt0.format(row.markets)}</td>
      <td class="num">${MP.fmt0.format(row.districts)}</td>
      <td class="num">${MP.fmt0.format(row.series)}</td>
      <td class="num">${MP.fmt0.format(row.forecastReady)}</td>
      <td class="nowrap muted">${MP.esc(row.last || '—')}</td>
      <td class="num"><a class="link" href="/explore.html?crop=${encodeURIComponent(row.crop)}">Explore →</a></td>
    </tr>
  `).join('');
}
