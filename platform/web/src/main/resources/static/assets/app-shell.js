// Builds the frame every page shares around its <main>: the page title, the tab bar to the main features,
// the account menu, and the layout height that stays above the on-screen keyboard. Needs /assets/http-auth-session.js.
(function (global, document) {
  'use strict';

  const ICON_START = '<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">';
  const FEATURES = [
    { path: '/conversation', name: '대화', icon: '<path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z"/>' },
    { path: '/finance', name: '지출', icon: '<rect x="3" y="6" width="18" height="13" rx="2.5"/><path d="M3 10h18"/>' },
    { path: '/todo', name: '할 일', icon: '<circle cx="12" cy="12" r="9"/><path d="M8 12l3 3 5-6"/>' },
    { path: '/family', name: '가족', icon: '<circle cx="9" cy="8" r="3.2"/><path d="M3 20c0-3.3 2.7-6 6-6s6 2.7 6 6"/><circle cx="17" cy="9" r="2.5"/><path d="M16 14.2c2.8.3 5 2.6 5 5.8"/>' },
    { path: '/knowledge', name: '지식 주입', icon: '<path d="M12 4v12M6 10l6 6 6-6"/><path d="M4 20h16"/>' }
  ];
  const ADMIN_PAGE = { path: '/admin', name: '관리' };
  const ACCOUNT_ICON = '<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4.4 3.6-8 8-8s8 3.6 8 8"/>';

  const ACCOUNT_HTML =
    '<button type="button" class="shell-account" aria-label="계정" popovertarget="shell-account-menu">' +
    ICON_START + ACCOUNT_ICON + '</svg></button>' +
    '<div id="shell-account-menu" class="shell-account-menu" popover>' +
    '  <a href="' + ADMIN_PAGE.path + '" hidden>' + ADMIN_PAGE.name + '</a>' +
    '  <button type="button" class="shell-logout" hidden>로그아웃</button>' +
    '  <p hidden>로그인하지 않았습니다.</p>' +
    '</div>';

  function element(tag, className, text) {
    const created = document.createElement(tag);
    created.className = className;
    if (text) created.textContent = text;
    return created;
  }

  function currentPageName() {
    const page = FEATURES.concat(ADMIN_PAGE).find(function (candidate) {
      return candidate.path === global.location.pathname;
    });
    return page ? page.name : '';
  }

  function tabOf(feature) {
    const link = element('a', '');
    link.href = feature.path;
    link.innerHTML = ICON_START + feature.icon + '</svg>';
    link.appendChild(element('span', '', feature.name));
    if (global.location.pathname === feature.path) link.setAttribute('aria-current', 'page');
    return link;
  }

  function tabBar() {
    const nav = element('nav', 'shell-tabs');
    nav.setAttribute('aria-label', '주요 기능');
    const brand = element('div', 'shell-brand');
    brand.innerHTML = '<img src="/assets/icons/icon-192.png?v=2" alt="">Home Second Brain';
    nav.append(brand, ...FEATURES.map(tabOf));
    return nav;
  }

  // Shows the large title in the page and, once it scrolls out of sight, the same name in the bar on top.
  function installTitle(main) {
    const name = currentPageName();
    const title = element('h1', 'shell-title', name);
    const bar = element('div', 'shell-bar', name);
    bar.setAttribute('aria-hidden', 'true');
    main.prepend(title);
    document.body.prepend(bar);
    new IntersectionObserver(function (entries) {
      document.documentElement.classList.toggle('shell-title-hidden', !entries[0].isIntersecting);
    }, { root: main, rootMargin: '-40px 0px 0px 0px' }).observe(title);
  }

  // Offers logout while the session is valid and the admin page to a household admin, checked each time the menu opens.
  async function showAccountChoices(menu) {
    const answers = await Promise.all([global.HomeSecondBrainAuth.restore(), fetch('/api/admin/import-jobs')]);
    const signedIn = answers[0].ok;
    menu.querySelector('button.shell-logout').hidden = !signedIn;
    menu.querySelector('p').hidden = signedIn;
    menu.querySelector('a').hidden = !answers[1].ok;
  }

  async function logout() {
    await global.HomeSecondBrainAuth.logout();
    global.location.reload();
  }

  function installAccountMenu() {
    const container = document.createElement('div');
    container.innerHTML = ACCOUNT_HTML;
    const menu = container.querySelector('.shell-account-menu');
    menu.addEventListener('beforetoggle', function (event) {
      if (event.newState === 'open') showAccountChoices(menu);
    });
    menu.querySelector('button.shell-logout').addEventListener('click', logout);
    document.body.append(...container.children);
  }

  function trackViewportHeight() {
    const applyHeight = function () {
      document.documentElement.style.setProperty('--viewport-height', global.visualViewport.height + 'px');
    };
    global.visualViewport.addEventListener('resize', applyHeight);
    applyHeight();
  }

  installTitle(document.querySelector('main'));
  document.body.append(tabBar());
  installAccountMenu();
  trackViewportHeight();
})(window, document);
