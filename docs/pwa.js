/* PWA installation, service worker and network-state UI. */
(() => {
  'use strict';

  const installButton = document.getElementById('install-button');
  const installDialog = document.getElementById('install-dialog');
  const offlineBanner = document.getElementById('offline-banner');
  let deferredInstallPrompt = null;

  function updateNetworkState() {
    const offline = navigator.onLine === false;
    offlineBanner.classList.toggle('is-hidden', !offline);
  }

  function hideInstallButton() {
    installButton.classList.add('is-hidden');
  }

  if ('serviceWorker' in navigator && window.isSecureContext) {
    window.addEventListener('load', () => {
      navigator.serviceWorker.register('./sw.js').catch(() => {
        // The site remains usable online if a browser or host blocks service workers.
      });
    }, { once: true });
  }

  window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault();
    deferredInstallPrompt = event;
    installButton.textContent = 'Yükle';
  });

  window.addEventListener('appinstalled', () => {
    deferredInstallPrompt = null;
    hideInstallButton();
  });

  installButton.addEventListener('click', async () => {
    if (!deferredInstallPrompt) {
      if (!installDialog.open) installDialog.showModal();
      return;
    }
    try {
      await deferredInstallPrompt.prompt();
      const choice = await deferredInstallPrompt.userChoice;
      if (choice && choice.outcome === 'accepted') hideInstallButton();
    } catch (_error) {
      if (!installDialog.open) installDialog.showModal();
    } finally {
      deferredInstallPrompt = null;
    }
  });

  document.getElementById('close-install-button').addEventListener('click', () => installDialog.close());
  installDialog.addEventListener('click', (event) => {
    if (event.target === installDialog) installDialog.close();
  });

  if (window.matchMedia('(display-mode: standalone)').matches || navigator.standalone === true) {
    hideInstallButton();
  }
  updateNetworkState();
  window.addEventListener('online', updateNetworkState);
  window.addEventListener('offline', updateNetworkState);
})();
