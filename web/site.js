'use strict';

// Shared helpers for the multi-page site. The overview page keeps its own app.js so the
// original single-page demo is untouched; every other page uses this namespace.
window.MP = (() => {
  const fmt = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 });
  const fmt0 = new Intl.NumberFormat('en-US', { maximumFractionDigits: 0 });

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

  function esc(value) {
    return String(value ?? '').replace(/[&<>"']/g, (character) => ({
      '&': '&amp;',
      '<': '&lt;',
      '>': '&gt;',
      '"': '&quot;',
      "'": '&#39;',
    }[character]));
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

  function unitShort(unit) {
    return (unit || '').replace(/^Rs\s*\/\s*/i, '').toLowerCase() || 'unit';
  }

  function query(name) {
    return new URLSearchParams(location.search).get(name);
  }

  function setActiveNav() {
    const page = document.body.dataset.page;
    document.querySelectorAll('.sitenav a').forEach((link) => {
      if (link.dataset.page === page) {
        link.setAttribute('aria-current', 'page');
      }
    });
  }

  function showError(error) {
    const banner = document.getElementById('error-banner');
    if (banner) {
      banner.classList.remove('hidden');
      banner.textContent = `Could not load this page: ${error && error.message ? error.message : error}`;
    }
    console.error(error);
  }

  function debounce(fn, wait) {
    let timer = null;
    return (...args) => {
      clearTimeout(timer);
      timer = setTimeout(() => fn(...args), wait);
    };
  }

  document.addEventListener('DOMContentLoaded', setActiveNav);

  return {
    fmt, fmt0, getJson, money, pct, esc, dateLong, dateShort, unitShort,
    query, showError, debounce,
  };
})();
