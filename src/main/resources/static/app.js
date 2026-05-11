(function () {
  'use strict';

  // ===== Particles =====
  (function () {
    var c = document.getElementById('particles');
    if (!c) return;
    for (var i = 0; i < 35; i++) {
      var d = document.createElement('div');
      d.style.cssText = 'position:absolute;width:3px;height:3px;background:rgba(255,80,0,.18);border-radius:50%;left:' + Math.random() * 100 + '%;top:' + Math.random() * 100 + '%;animation:pf ' + (3 + Math.random() * 4) + 's ease-in-out infinite ' + (Math.random() * 2) + 's';
      c.appendChild(d);
    }
    var s = document.createElement('style');
    s.textContent = '@keyframes pf{0%,100%{transform:translate(0,0);opacity:.4}50%{transform:translate(12px,-18px);opacity:.9}}';
    document.head.appendChild(s);
  })();

  // ===== Countdown =====
  function updateCountdown() {
    var now = new Date(), next = new Date(now);
    next.setHours(14, 0, 0, 0);
    if (now >= next) next.setDate(next.getDate() + 1);
    var diff = next - now, pad = function (n) { return (n < 10 ? '0' : '') + n; };
    var el = function (id) { return document.getElementById(id); };
    if (el('hours')) el('hours').textContent = pad(Math.floor(diff / 3600000));
    if (el('minutes')) el('minutes').textContent = pad(Math.floor((diff % 3600000) / 60000));
    if (el('seconds')) el('seconds').textContent = pad(Math.floor((diff % 60000) / 1000));
  }
  updateCountdown(); setInterval(updateCountdown, 1000);

  // ===== API =====
  var TK = 'seckill_token', RK = 'seckill_role';
  /* 使用 sessionStorage：每个标签页独立登录态，可多开标签用不同账号同时秒杀 */
  function getToken() { return sessionStorage.getItem(TK); }
  function setToken(t) { t ? sessionStorage.setItem(TK, t) : sessionStorage.removeItem(TK); }
  function getRole() { return sessionStorage.getItem(RK); }
  function setRole(r) { r ? sessionStorage.setItem(RK, r) : sessionStorage.removeItem(RK); }
  function hdrs() { var h = { 'Content-Type': 'application/json' }; var t = getToken(); if (t) h['Authorization'] = 'Bearer ' + t; return h; }
  function api(method, url, body) {
    var opts = { method: method, headers: hdrs() };
    if (body) opts.body = JSON.stringify(body);
    return fetch(url, opts).then(function (r) {
      if (r.ok) return r.json();
      return r.json().then(function (b) { throw new Error((b && b.error) || '请求失败'); }).catch(function (e) { throw e.message ? e : new Error('请求失败'); });
    });
  }

  // ===== Toast =====
  var toast = document.getElementById('toast');
  function showToast(msg) { if (!toast) return; toast.querySelector('.toast-message').textContent = msg || '操作成功'; toast.classList.add('is-visible'); setTimeout(function () { toast.classList.remove('is-visible'); }, 2500); }

  // ===== AI Smart Assistant v2.0 =====
  (function () {
    var aiFab = document.getElementById('aiFab');
    var aiChatWindow = document.getElementById('aiChatWindow');
    var closeAiChat = document.getElementById('closeAiChat');
    var aiChatInput = document.getElementById('aiChatInput');
    var sendAiMsg = document.getElementById('sendAiMsg');
    var aiChatMessages = document.getElementById('aiChatMessages');

    if (!aiFab) return;

    aiFab.onclick = function () {
      aiChatWindow.classList.toggle('is-open');
      if (aiChatWindow.classList.contains('is-open')) {
        aiChatInput.focus();
      }
    };

    closeAiChat.onclick = function () {
      aiChatWindow.classList.remove('is-open');
    };

    // Format AI response text: convert \n to <br> and bold **text**
    function formatAiText(text) {
      return text
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
        .replace(/\n/g, '<br>');
    }

    function sleep(ms) {
      return new Promise(function (resolve) { setTimeout(resolve, ms); });
    }

    function getThinkingDelay(stepText, index) {
      var length = stepText ? stepText.length : 0;
      var delay = 320 + Math.min(length * 18, 880);
      if (index === 0) delay += 180;
      return Math.max(360, Math.min(delay, 1250));
    }

    function renderSuggestions(data) {
      var suggestions = data && Array.isArray(data.suggestions) ? data.suggestions : [];
      if (!suggestions.length) return;

      var wrap = document.createElement('div');
      wrap.className = 'chat-msg ai';
      wrap.innerHTML = '<div class="msg-avatar">🤖</div><div class="msg-content"><div class="ai-quick-actions"></div></div>';
      var actions = wrap.querySelector('.ai-quick-actions');
      suggestions.slice(0, 4).forEach(function (item) {
        var btn = document.createElement('button');
        btn.className = 'ai-chip';
        btn.setAttribute('data-msg', item);
        btn.textContent = item;
        actions.appendChild(btn);
      });
      aiChatMessages.appendChild(wrap);
      aiChatMessages.scrollTop = aiChatMessages.scrollHeight;
    }

    function addMessage(text, isAi) {
      var msgDiv = document.createElement('div');
      msgDiv.className = 'chat-msg ' + (isAi ? 'ai' : 'user');
      if (isAi) {
        msgDiv.innerHTML = '<div class="msg-avatar">🤖</div><div class="msg-content"><div class="msg-bubble">' + formatAiText(text) + '</div></div>';
      } else {
        msgDiv.innerHTML = '<div class="msg-content"><div class="msg-bubble">' + formatAiText(text) + '</div></div>';
      }
      aiChatMessages.appendChild(msgDiv);
      aiChatMessages.scrollTop = aiChatMessages.scrollHeight;
    }

    async function addAiResponse(reply, intent, data, thinking) {
      if (thinking && thinking.length > 0) {
        var thinkWrap = document.createElement('div');
        thinkWrap.className = 'chat-msg ai';
        thinkWrap.innerHTML = '<div class="msg-avatar">🧠</div><div class="msg-content">' +
          '<div class="think-block is-thinking">' +
            '<div class="think-toggle">💭 思考过程 <span class="think-arrow">▼</span></div>' +
            '<div class="think-status">正在分析需求并匹配数据库商品...</div>' +
            '<div class="think-body"></div>' +
          '</div></div>';
        aiChatMessages.appendChild(thinkWrap);

        var block = thinkWrap.querySelector('.think-block');
        var toggle = thinkWrap.querySelector('.think-toggle');
        var body = thinkWrap.querySelector('.think-body');
        var arrow = thinkWrap.querySelector('.think-arrow');
        var status = thinkWrap.querySelector('.think-status');

        toggle.onclick = function () {
          if (body.style.display === 'none') {
            body.style.display = 'block';
            if (status) status.style.display = 'block';
            arrow.textContent = '▼';
          } else {
            body.style.display = 'none';
            if (status) status.style.display = 'none';
            arrow.textContent = '▶';
          }
          aiChatMessages.scrollTop = aiChatMessages.scrollHeight;
        };

        aiChatMessages.scrollTop = aiChatMessages.scrollHeight;
        await sleep(450);

        for (var i = 0; i < thinking.length; i++) {
          var step = document.createElement('div');
          step.className = 'think-step think-step-enter';
          step.innerHTML = formatAiText(thinking[i]);
          body.appendChild(step);
          aiChatMessages.scrollTop = aiChatMessages.scrollHeight;
          await sleep(getThinkingDelay(thinking[i], i));
        }

        block.classList.remove('is-thinking');
        block.classList.add('is-done');
        if (status) status.textContent = '思考完成，正在组织回答...';
        aiChatMessages.scrollTop = aiChatMessages.scrollHeight;
        await sleep(420);
      }

      addMessage(reply, true);
      renderSuggestions(data);
    }

    function showTyping() {
      var typingDiv = document.createElement('div');
      typingDiv.className = 'chat-msg ai typing-indicator-wrap';
      typingDiv.id = 'aiTyping';
      typingDiv.innerHTML = '<div class="msg-avatar">🤖</div><div class="msg-content"><div class="msg-bubble typing-bubble"><span class="typing-dot"></span><span class="typing-dot"></span><span class="typing-dot"></span></div></div>';
      aiChatMessages.appendChild(typingDiv);
      aiChatMessages.scrollTop = aiChatMessages.scrollHeight;
    }

    function hideTyping() {
      var el = document.getElementById('aiTyping');
      if (el) el.remove();
    }

    function handleSend(msgOverride) {
      var msg = msgOverride || aiChatInput.value.trim();
      if (!msg) return;

      addMessage(msg, false);
      aiChatInput.value = '';
      showTyping();

      // 使用Agent API替代原来的AI Chat API
      api('POST', '/api/agent/chat', { message: msg })
        .then(function (res) {
          hideTyping();
          return addAiResponse(res.reply, res.intent, res.data || {}, res.thinking || []);
        })
        .catch(function (err) {
          hideTyping();
          // 降级：使用原有AI接口
          api('POST', '/api/ai/chat', { message: msg, userId: 'current' })
            .then(function (fallbackRes) {
              addMessage(fallbackRes.reply, true);
            })
            .catch(function () {
              addMessage('抱歉，助手暂时无法响应：' + err.message, true);
            });
        });
    }

    // 根据意图返回标签文本
    function getIntentLabel(intent) {
      if (!intent) return '';
      var labels = {
        'QUERY_STOCK': '📦 库存查询',
        'QUERY_PRICE': '💰 价格查询',
        'BUY_NOW': '🛒 立即下单',
        'BUY_SUCCESS': '✅ 抢购成功',
        'BUY_FAILED': '❌ 抢购失败',
        'BUY_NO_STOCK': '⚠️ 无库存',
        'JOIN_WAITLIST': '📋 加入候补',
        'WAITLIST_SUCCESS': '✅ 候补成功',
        'GET_TICKET': '🎫 获取票据',
        'TICKET_SUCCESS': '✅ 票据获取',
        'QUERY_ORDERS': '📦 订单查询',
        'ORDERS_EMPTY': '📦 暂无订单',
        'RECOMMEND': '🎯 智能推荐',
        'RECOMMEND_GUIDE': '🧭 导购引导',
        'RECOMMEND_EMPTY': '🎯 暂无推荐',
        'GREETING': '👋 问候',
        'HELP': '📖 帮助',
        'CLARIFY': '❓ 需要澄清'
      };
      return labels[intent] || '';
    }

    sendAiMsg.onclick = function () { handleSend(); };
    aiChatInput.onkeypress = function (e) {
      if (e.key === 'Enter') handleSend();
    };

    // Quick action chips
    document.addEventListener('click', function (e) {
      if (e.target.classList.contains('ai-chip')) {
        var msg = e.target.getAttribute('data-msg');
        if (msg) {
          if (!aiChatWindow.classList.contains('is-open')) {
            aiChatWindow.classList.add('is-open');
          }
          handleSend(msg);
        }
      }
    });
  })();

  // ===== Page Router =====
  var currentPage = 'home';
  function showPage(name) {
    currentPage = name;
    document.querySelectorAll('.page-section').forEach(function (el) { el.style.display = 'none'; });
    var t = document.getElementById('page-' + name);
    if (t) t.style.display = 'block';
    document.querySelectorAll('.nav-link').forEach(function (a) { a.classList.toggle('active', a.getAttribute('data-page') === name); });
    if (name === 'home') loadLiveFeed();
    if (name === 'products') { loadCategories(); loadProducts(); }
    if (name === 'ranking') loadRanking();
    if (name === 'coupons') loadCoupons();
    if (name === 'group') loadGroups();
    if (name === 'orders') loadOrders();
    if (name === 'profile') loadProfile();
    if (name === 'admin') { loadStats(); loadAdminProducts(); loadHealth(); loadMetrics(); startMetricsPoll(); } else { stopMetricsPoll(); }
    window.scrollTo(0, 0);
  }
  var metricsPollTimer = null;
  function loadMetrics() {
    api('GET', '/api/admin/metrics/realtime').then(function (d) {
      var el = function (id) { return document.getElementById(id); };
      if (el('metricQPS')) el('metricQPS').textContent = d.currentQPS != null ? d.currentQPS : 0;
      if (el('metricReq60')) el('metricReq60').textContent = d.totalReqLast60 != null ? d.totalReqLast60 : 0;
      if (el('metricSuccess60')) el('metricSuccess60').textContent = d.totalSuccessLast60 != null ? d.totalSuccessLast60 : 0;
      var arr = d.reqPerSec || [];
      drawMetricsChart(arr);
    }).catch(function () {});
    api('GET', '/api/admin/metrics/overview').then(function (d) {
      if (document.getElementById('metricLimitReject')) document.getElementById('metricLimitReject').textContent = d.limitRejectCount != null ? d.limitRejectCount : 0;
      var cs = d.cacheStats || {};
      var rate = cs.hitRate != null ? (cs.hitRate * 100).toFixed(1) : 0;
      if (document.getElementById('metricCacheRate')) document.getElementById('metricCacheRate').textContent = rate + '%';
    }).catch(function () {});
  }
  function drawMetricsChart(reqPerSec) {
    var canvas = document.getElementById('metricsChart');
    if (!canvas || !reqPerSec.length) return;
    var ctx = canvas.getContext('2d');
    var w = canvas.width, h = canvas.height;
    ctx.clearRect(0, 0, w, h);
    var max = Math.max.apply(null, reqPerSec) || 1;
    var barW = Math.max(1, (w - 60) / reqPerSec.length - 1);
    reqPerSec.forEach(function (v, i) {
      var x = 30 + i * (barW + 1);
      var barH = max > 0 ? (v / max) * (h - 20) : 0;
      ctx.fillStyle = v > 0 ? 'rgba(251,191,36,0.8)' : 'rgba(255,255,255,0.06)';
      ctx.fillRect(x, h - 10 - barH, barW, barH);
    });
  }
  function startMetricsPoll() { stopMetricsPoll(); metricsPollTimer = setInterval(loadMetrics, 2000); }
  function stopMetricsPoll() { if (metricsPollTimer) { clearInterval(metricsPollTimer); metricsPollTimer = null; } }
  document.querySelectorAll('.nav-link').forEach(function (a) { a.addEventListener('click', function (e) { var page = a.getAttribute('data-page'); if (page) { e.preventDefault(); showPage(page); } }); });
  document.getElementById('goToProducts').addEventListener('click', function (e) { e.preventDefault(); showPage('products'); });
  document.addEventListener('click', function (e) {
    var card = e.target.closest('.shortcut-card');
    if (card) { e.preventDefault(); var p = card.getAttribute('data-page'); if (p) showPage(p); }
  });
  // ===== User UI =====
  var currentUser = null;
  function updateUI(user) {
    function updateAuthUI() {
      var info = document.getElementById('userInfo');
      var badge = document.getElementById('roleBadge');
      var login = document.getElementById('loginBtn');
      var reg = document.getElementById('registerBtn');
      var logout = document.getElementById('logoutBtn');
      if (user) {
        info.textContent = user.nickname || user.phone; info.style.display = 'inline';
        badge.textContent = user.role === 'ADMIN' ? '管理员' : '用户';
        badge.className = 'role-badge ' + (user.role === 'ADMIN' ? 'role-admin' : 'role-user'); badge.style.display = 'inline';
        login.style.display = 'none'; reg.style.display = 'none'; logout.style.display = 'inline-block';
        document.getElementById('navOrders').style.display = 'inline';
        document.getElementById('navProfile').style.display = 'inline';
        document.getElementById('navAdmin').style.display = user.role === 'ADMIN' ? 'inline' : 'none';
        var adminCreateEl = document.getElementById('redpacketAdminCreate');
        if (adminCreateEl) adminCreateEl.style.display = user.role === 'ADMIN' ? 'block' : 'none';
      } else {
        info.style.display = 'none'; badge.style.display = 'none';
        login.style.display = 'inline-block'; reg.style.display = 'inline-block'; logout.style.display = 'none';
        ['navOrders', 'navProfile', 'navAdmin'].forEach(function (id) { document.getElementById(id).style.display = 'none'; });
        var adminCreateEl = document.getElementById('redpacketAdminCreate');
        if (adminCreateEl) adminCreateEl.style.display = 'none';
      }
    }
    updateAuthUI();
    currentUser = user;
    if (currentPage === 'products') reloadProductsView();
  }

  // ===== Auth Modal =====
  var authModal = document.getElementById('authModal');
  var panels = { login: 'loginPanel', register: 'registerPanel', adminLogin: 'adminLoginPanel', adminRegister: 'adminRegisterPanel' };
  function openAuth(p) { document.querySelectorAll('.auth-panel').forEach(function (el) { el.classList.remove('active'); }); document.querySelectorAll('.auth-tab').forEach(function (t) { t.classList.toggle('active', t.getAttribute('data-tab') === p); }); document.querySelectorAll('.form-error').forEach(function (e) { e.textContent = ''; }); var el = document.getElementById(panels[p]); if (el) el.classList.add('active'); authModal.classList.add('is-open'); }
  function closeAuth() { authModal.classList.remove('is-open'); }
  document.getElementById('loginBtn').addEventListener('click', function () { openAuth('login'); });
  document.getElementById('registerBtn').addEventListener('click', function () { openAuth('register'); });
  document.getElementById('closeAuthModal').addEventListener('click', closeAuth);
  authModal.querySelector('.modal-overlay').addEventListener('click', closeAuth);
  document.querySelectorAll('.auth-tab').forEach(function (t) { t.addEventListener('click', function () { openAuth(t.getAttribute('data-tab')); }); });

  function onAuthOk(d) { setToken(d.token); setRole(d.role); updateUI({ id: d.userId, nickname: d.nickname, phone: d.phone, role: d.role }); closeAuth(); showToast(d.role === 'ADMIN' ? '管理员登录成功' : '登录成功'); }
  document.getElementById('loginForm').addEventListener('submit', function (e) { e.preventDefault(); var f = this; api('POST', '/api/login', { phone: f.phone.value.trim(), password: f.password.value }).then(function (d) { if (d.role === 'ADMIN') { document.getElementById('loginError').textContent = '该账号是管理员，请使用管理员登录'; return; } onAuthOk(d); }).catch(function (err) { document.getElementById('loginError').textContent = err.message; }); });
  document.getElementById('registerForm').addEventListener('submit', function (e) { e.preventDefault(); var f = this; api('POST', '/api/register', { phone: f.phone.value.trim(), password: f.password.value, nickname: f.nickname.value.trim() || null }).then(onAuthOk).catch(function (err) { document.getElementById('registerError').textContent = err.message; }); });
  document.getElementById('adminLoginForm').addEventListener('submit', function (e) { e.preventDefault(); var f = this; api('POST', '/api/login', { phone: f.phone.value.trim(), password: f.password.value }).then(function (d) { if (d.role !== 'ADMIN') { document.getElementById('adminLoginError').textContent = '该账号不是管理员'; return; } onAuthOk(d); }).catch(function (err) { document.getElementById('adminLoginError').textContent = err.message; }); });
  document.getElementById('adminRegisterForm').addEventListener('submit', function (e) { e.preventDefault(); var f = this; api('POST', '/api/admin/register', { adminKey: f.adminKey.value, phone: f.phone.value.trim(), password: f.password.value, nickname: f.nickname.value.trim() || null }).then(onAuthOk).catch(function (err) { document.getElementById('adminRegisterError').textContent = err.message; }); });
  document.getElementById('logoutBtn').addEventListener('click', function () { fetch('/api/logout', { method: 'POST', headers: hdrs() }).catch(function () {}); setToken(null); setRole(null); updateUI(null); showPage('home'); showToast('已退出'); });

  // ===== Products =====
  function fmtPrice(c) { return '¥' + (c / 100).toFixed(2); }
  var productsGrid = document.getElementById('productsGrid');
  function isAdminUser() { return !!(currentUser && currentUser.role === 'ADMIN'); }
  function buildProductCardHtml(p) {
    var disabled = p.stock != null && p.stock <= 0;
    var soldCount = p.soldCount || p.salesCount || 0;
    var initialStock = (p.stock || 0) + soldCount;
    var progressPct = initialStock > 0 ? (soldCount / initialStock * 100) : 0;
    progressPct = Math.min(100, Math.max(0, progressPct));
    var progressStatus = progressPct >= 99 ? 'critical' : progressPct >= 80 ? 'warning' : progressPct >= 50 ? 'hot' : 'normal';
    var now = Date.now();
    var start = p.seckillStartTime ? new Date(p.seckillStartTime).getTime() : 0;
    var end = p.seckillEndTime ? new Date(p.seckillEndTime).getTime() : 0;
    var timeLabel = '';
    var canReserve = false;
    if (start && now < start) {
      timeLabel = '<span class="product-time upcoming">即将开始</span>';
      canReserve = true;
    } else if (end && now > end) {
      timeLabel = '<span class="product-time ended">已结束</span>';
    } else if (start && end) {
      timeLabel = '<span class="product-time ongoing">秒杀中</span>';
    }
    var alertHtml = '';
    if (progressPct >= 99) alertHtml = '<span class="stock-progress-alert critical">最后库存！</span>';
    else if (progressPct >= 80) alertHtml = '<span class="stock-progress-alert warning">仅剩' + (100 - Math.floor(progressPct)) + '%</span>';
    var reserveHtml = canReserve ? '<button class="btn-reserve" data-pid="' + p.id + '">预约提醒</button>' : '';
    var imgHtml = p.imageUrl ? '<img src="' + esc(p.imageUrl) + '" alt="" class="product-img">' : '<span class="product-emoji">📦</span>';
    var adminEditHtml = isAdminUser() ? '<button class="btn-small btn-admin btn-edit-seckill" data-pid="' + p.id + '">编辑商品</button>' : '';
    return '<article class="product-card">' +
      '<div class="product-image"><span class="product-id-badge">ID: ' + p.id + '</span>' + imgHtml + timeLabel + '</div>' +
      '<div class="product-info"><h3 class="product-name">' + esc(p.name) + '</h3>' +
      (p.description ? '<p class="product-desc">' + esc(p.description).substring(0, 50) + '</p>' : '') +
      '<div class="product-prices"><span class="seckill-price">' + fmtPrice(p.seckillPrice || 0) + '</span><span class="original-price">' + fmtPrice(p.originalPrice || 0) + '</span></div>' +
      '<div class="stock-progress-section"><div class="stock-progress-wrap"><div class="stock-progress-bar ' + progressStatus + '" style="width:' + progressPct + '%"></div><span class="stock-progress-text">' + progressPct.toFixed(0) + '%</span></div>' +
      '<div class="stock-progress-info"><span class="stock-progress-stats">已抢 <strong>' + soldCount + '</strong> / ' + initialStock + ' 件</span>' + alertHtml + '</div></div>' +
      '<div class="like-section" style="margin-bottom:0.5rem;padding:0.5rem;"><button class="btn-like btn-like-card" data-pid="' + p.id + '"><span class="like-icon">❤️</span><span>点赞</span></button><span class="like-count like-count-card" data-pid="' + p.id + '">0</span></div>' +
      '<div class="product-actions-row">' +
        '<button class="btn-seckill" ' + (disabled ? 'disabled' : '') + ' data-pid="' + p.id + '">' + (disabled ? '已抢光' : '立即秒杀') + '</button>' +
        '<button class="btn-group" data-pid="' + p.id + '">发起拼团</button>' +
        reserveHtml + adminEditHtml +
      '</div></div></article>';
  }
  function renderProductCards(list) {
    if (!list || list.length === 0) { productsGrid.innerHTML = '<p class="products-empty">暂无商品</p>'; return; }
    productsGrid.innerHTML = list.map(buildProductCardHtml).join('');
    loadProductLikes(list.map(function(p) { return p.id; }));
  }
  function reloadProductsView() {
    if (!productsGrid || currentPage !== 'products') return;
    if (currentCategoryId) {
      api('GET', '/api/categories/' + currentCategoryId + '/products').then(function (list) {
        renderProductCards(list);
      }).catch(function () { productsGrid.innerHTML = '<p class="products-empty">加载失败</p>'; });
    } else {
      loadProducts();
    }
  }
  function loadProducts(query) {
    var url = query ? '/api/products/search?q=' + encodeURIComponent(query) : '/api/products';
    api('GET', url).then(function (list) {
      renderProductCards(list);
    }).catch(function () { productsGrid.innerHTML = '<p class="products-empty">加载失败</p>'; });
  }

  // 加载商品列表的点赞状态
  function loadProductLikes(productIds) {
    productIds.forEach(function(pid) {
      api('GET', '/api/interaction/like/' + pid).then(function(d) {
        var countEl = document.querySelector('.like-count-card[data-pid="' + pid + '"]');
        var btn = document.querySelector('.btn-like-card[data-pid="' + pid + '"]');
        if (countEl) countEl.textContent = d.likeCount || 0;
        if (btn && d.hasLiked) {
          btn.classList.add('liked');
          btn.querySelector('span:last-child').textContent = '已赞';
        }
      }).catch(function() {});
    });
  }
  productsGrid.addEventListener('click', function (e) {
    // 处理点赞按钮
    var likeBtn = e.target.closest('.btn-like-card');
    if (likeBtn) {
      var pid = parseInt(likeBtn.getAttribute('data-pid'));
      if (!getToken()) { openAuth('login'); return; }
      var isLiked = likeBtn.classList.contains('liked');
      var method = isLiked ? 'DELETE' : 'POST';
      likeBtn.disabled = true;
      api(method, '/api/interaction/like/' + pid).then(function(r) {
        likeBtn.disabled = false;
        if (r.success) {
          var countEl = document.querySelector('.like-count-card[data-pid="' + pid + '"]');
          if (countEl) {
            countEl.textContent = r.likeCount || 0;
            countEl.style.animation = 'none';
            countEl.offsetHeight;
            countEl.style.animation = 'countPulse 0.3s ease';
          }
          if (isLiked) {
            likeBtn.classList.remove('liked');
            likeBtn.querySelector('span:last-child').textContent = '点赞';
          } else {
            likeBtn.classList.add('liked');
            likeBtn.querySelector('span:last-child').textContent = '已赞';
          }
          showToast(r.message);
        } else {
          showToast(r.message || '操作失败');
        }
      }).catch(function(err) {
        likeBtn.disabled = false;
        showToast(err.message);
      });
      return;
    }
    // 处理秒杀按钮
    var btn = e.target.closest('.btn-seckill');
    if (!btn || btn.disabled) return;
    if (!getToken()) { openAuth('login'); return; }
    btn.disabled = true; btn.textContent = '抢购中...';
    api('POST', '/api/seckill/do', { productId: parseInt(btn.getAttribute('data-pid')), quantity: 1 })
      .then(function (r) { showToast(r.message || (r.success ? '秒杀成功' : '秒杀失败')); loadProducts(); })
      .catch(function (err) { showToast(err.message); loadProducts(); });
    return;
  });

  // 处理拼团按钮
  productsGrid.addEventListener('click', function (e) {
    var groupBtn = e.target.closest('.btn-group');
    if (!groupBtn) return;
    if (!getToken()) { openAuth('login'); return; }
    var pid = parseInt(groupBtn.getAttribute('data-pid'), 10);
    if (!pid) return;
    groupBtn.disabled = true;
    groupBtn.textContent = '发起中...';
    api('POST', '/api/group/create', { productId: pid, targetSize: 3, expireMinutes: 60 }).then(function (r) {
      groupBtn.disabled = false;
      groupBtn.textContent = '发起拼团';
      if (r.success) {
        showToast('拼团已创建，ID：' + (r.group && r.group.id ? r.group.id : ''));
        loadGroups();
      } else {
        showToast(r.message || '创建拼团失败');
      }
    }).catch(function (err) {
      groupBtn.disabled = false;
      groupBtn.textContent = '发起拼团';
      showToast(err.message || '创建拼团失败');
    });
  });

  // 处理预约提醒按钮
  productsGrid.addEventListener('click', function (e) {
    var reserveBtn = e.target.closest('.btn-reserve');
    if (!reserveBtn) return;
    if (!getToken()) { openAuth('login'); return; }
    var pid = parseInt(reserveBtn.getAttribute('data-pid'), 10);
    if (!pid) return;
    var reserved = reserveBtn.classList.contains('reserved');
    var method = reserved ? 'DELETE' : 'POST';
    reserveBtn.disabled = true;
    reserveBtn.textContent = reserved ? '取消中...' : '预约中...';
    api(method, '/api/seckill/reserve/' + pid).then(function (r) {
      reserveBtn.disabled = false;
      if (r.success) {
        if (reserved) {
          reserveBtn.classList.remove('reserved');
          reserveBtn.textContent = '预约提醒';
        } else {
          reserveBtn.classList.add('reserved');
          reserveBtn.textContent = '已预约';
        }
      }
      showToast(r.message || (reserved ? '已取消预约' : '预约成功'));
    }).catch(function (err) {
      reserveBtn.disabled = false;
      reserveBtn.textContent = reserved ? '已预约' : '预约提醒';
      showToast(err.message || '操作失败');
    });
  });

  productsGrid.addEventListener('click', function (e) {
    var editBtn = e.target.closest('.btn-edit-seckill');
    if (!editBtn) return;
    openAdminProductEditor(editBtn.getAttribute('data-pid'));
  });

  document.getElementById('searchBtn').addEventListener('click', function () { loadProducts(document.getElementById('searchInput').value.trim()); });
  document.getElementById('searchInput').addEventListener('keydown', function (e) { if (e.key === 'Enter') loadProducts(this.value.trim()); });

  // ===== Live Feed =====
  function loadLiveFeed() {
    api('GET', '/api/seckill/recent').then(function (list) {
      var c = document.getElementById('liveFeed');
      if (!list || list.length === 0) { c.innerHTML = '<p class="products-empty">暂无秒杀记录</p>'; return; }
      c.innerHTML = '<div class="feed-list">' + list.map(function (o) {
        return '<div class="feed-item"><span class="feed-user">' + esc(o.userHint || '***') + '</span><span class="feed-action">抢购了</span><span class="feed-product">' + esc(o.productName) + '</span><span class="feed-price">' + fmtPrice(o.totalAmount || 0) + '</span><span class="feed-time">' + fmtTimeShort(o.createdAt) + '</span></div>';
      }).join('') + '</div>';
    }).catch(function () { document.getElementById('liveFeed').innerHTML = '<p class="products-empty">暂无记录</p>'; });
  }

  // ===== Orders =====
  var currentOrderFilter = '';
  function loadOrders() {
    var c = document.getElementById('ordersContent');
    if (!getToken()) { c.innerHTML = '<p class="products-empty">请先登录</p>'; return; }
    api('GET', '/api/orders').then(function (list) {
      var filtered = currentOrderFilter ? list.filter(function (o) { return o.payStatus === currentOrderFilter; }) : list;
      if (!filtered || filtered.length === 0) { c.innerHTML = '<p class="products-empty">暂无订单</p>'; return; }
      c.innerHTML = filtered.map(function (o) {
        var actions = '';
        var amountDisplay = (o.payAmount != null ? o.payAmount : o.effectivePayAmount != null ? o.effectivePayAmount : o.totalAmount) || 0;
        if (o.payStatus === 'PENDING') {
          var payAttrs = 'data-ono="' + o.orderNo + '" data-amount="' + (o.totalAmount || 0) + '" data-type="' + (o.type || 'SECKILL') + '" data-product-name="' + esc(o.productName || '') + '"';
          actions = '<button class="btn-small btn-pay" ' + payAttrs + '>立即支付</button><button class="btn-small btn-cancel" data-ono="' + o.orderNo + '">取消订单</button>';
        }
        var typeTag = o.type === 'AUCTION' ? '<span class="order-type-tag auction">竞价</span>' : '';
        var couponHint = (o.couponDiscount > 0) ? '<span class="order-coupon-hint">已优惠 ' + fmtPrice(o.couponDiscount) + '</span>' : '';
        return '<div class="order-card"><div class="order-header"><span class="order-no">订单号：' + o.orderNo + '</span>' + typeTag + '<span class="order-status ' + o.payStatus.toLowerCase() + '">' + statusText(o.payStatus) + '</span></div>' +
          '<div class="order-body"><div class="order-product"><span class="order-product-name">' + esc(o.productName || '') + '</span><span class="order-qty">x' + (o.quantity || 1) + '</span></div><div class="order-meta"><span class="order-amount">' + fmtPrice(amountDisplay) + '</span>' + couponHint + '<span class="order-time">' + fmtTime(o.createdAt) + '</span></div></div>' +
          (actions ? '<div class="order-actions">' + actions + '</div>' : '') + '</div>';
      }).join('');
    }).catch(function () { c.innerHTML = '<p class="products-empty">加载失败</p>'; });
  }
  document.querySelectorAll('.order-tab').forEach(function (t) {
    t.addEventListener('click', function () {
      document.querySelectorAll('.order-tab').forEach(function (x) { x.classList.remove('active'); });
      t.classList.add('active'); currentOrderFilter = t.getAttribute('data-status'); loadOrders();
    });
  });
  document.getElementById('ordersContent').addEventListener('click', function (e) {
    var pay = e.target.closest('.btn-pay'), cancel = e.target.closest('.btn-cancel');
    if (cancel) {
      api('POST', '/api/orders/' + cancel.getAttribute('data-ono') + '/cancel').then(function () { showToast('已取消'); loadOrders(); }).catch(function (err) { showToast(err.message); });
      return;
    }
    if (pay) {
      var orderNo = pay.getAttribute('data-ono');
      var orderType = pay.getAttribute('data-type') || 'SECKILL';
      if (orderType !== 'SECKILL') {
        api('POST', '/api/orders/' + orderNo + '/pay').then(function () { showToast('支付成功'); loadOrders(); }).catch(function (err) { showToast(err.message); });
        return;
      }
      openPayModal({
        orderNo: orderNo,
        totalAmount: parseInt(pay.getAttribute('data-amount'), 10) || 0,
        productName: pay.getAttribute('data-product-name') || ''
      });
    }
  });
  function openPayModal(order) {
    var overlay = document.getElementById('payModalOverlay');
    var info = document.getElementById('payOrderInfo');
    var amountEl = document.getElementById('payOrderAmount');
    var select = document.getElementById('payCouponSelect');
    var discountRow = document.getElementById('payDiscountRow');
    var discountText = document.getElementById('payDiscountText');
    var finalEl = document.getElementById('payFinalAmount');
    if (!overlay || !order) return;
    info.textContent = order.orderNo + ' · ' + (order.productName || '');
    amountEl.textContent = '¥' + (order.totalAmount / 100).toFixed(2);
    select.innerHTML = '<option value="">不使用</option>';
    discountRow.style.display = 'none';
    finalEl.textContent = '¥' + (order.totalAmount / 100).toFixed(2);
    overlay.dataset.orderNo = order.orderNo;
    overlay.dataset.orderAmount = String(order.totalAmount);
    overlay.dataset.selectedCouponId = '';
    api('GET', '/api/user/coupons?status=UNUSED').then(function (list) {
      var minAmount = order.totalAmount;
      (list || []).filter(function (uc) { return (uc.minAmount || 0) <= minAmount; }).forEach(function (uc) {
        var valueText = uc.couponType === 'PERCENT' ? (uc.couponValue / 10).toFixed(1) + '折' : '¥' + (uc.couponValue / 100).toFixed(0);
        var opt = document.createElement('option');
        opt.value = uc.id;
        opt.setAttribute('data-type', uc.couponType || 'AMOUNT');
        opt.setAttribute('data-value', String(uc.couponValue || 0));
        opt.textContent = (uc.couponName || '优惠券') + ' ' + valueText;
        select.appendChild(opt);
      });
    }).catch(function () {});
    select.onchange = function () {
      var amount = parseInt(overlay.dataset.orderAmount, 10) || 0;
      var chosen = select.options[select.selectedIndex];
      var discount = 0;
      if (chosen && chosen.value) {
        var t = chosen.getAttribute('data-type');
        var v = parseInt(chosen.getAttribute('data-value'), 10) || 0;
        discount = t === 'PERCENT' ? Math.floor(amount * (100 - v) / 100) : v;
      }
      var payAmount = Math.max(0, amount - discount);
      discountRow.style.display = discount > 0 ? 'block' : 'none';
      discountText.textContent = '¥' + (discount / 100).toFixed(2);
      finalEl.textContent = '¥' + (payAmount / 100).toFixed(2);
      overlay.dataset.selectedCouponId = chosen && chosen.value ? chosen.value : '';
    };
    overlay.style.display = 'flex';
  }
  function closePayModal() {
    var overlay = document.getElementById('payModalOverlay');
    if (overlay) overlay.style.display = 'none';
  }
  document.getElementById('payModalClose').addEventListener('click', closePayModal);
  document.getElementById('payModalCancel').addEventListener('click', closePayModal);
  document.getElementById('payModalOverlay').addEventListener('click', function (e) { if (e.target === this) closePayModal(); });
  document.getElementById('payModalConfirm').addEventListener('click', function () {
    var overlay = document.getElementById('payModalOverlay');
    var orderNo = overlay.dataset.orderNo;
    var userCouponId = overlay.dataset.selectedCouponId;
    var body = userCouponId ? { userCouponId: parseInt(userCouponId, 10) } : {};
    api('POST', '/api/orders/' + orderNo + '/pay', body).then(function () {
      showToast('支付成功');
      closePayModal();
      loadOrders();
    }).catch(function (err) { showToast(err.message || '支付失败'); });
  });

  // ===== Profile =====
  function loadProfile() {
    if (!getToken()) return;
    api('GET', '/api/me').then(function (d) {
      document.getElementById('profilePhone').textContent = d.phone || '-';
      document.getElementById('profileRole').textContent = d.role === 'ADMIN' ? '管理员' : '普通用户';
      document.getElementById('profileNickname').value = d.nickname || '';
    }).catch(function () {});
    loadAddresses();
  }
  document.getElementById('saveNickname').addEventListener('click', function () {
    var v = document.getElementById('profileNickname').value.trim();
    if (!v) return;
    api('PUT', '/api/user/profile/nickname', { nickname: v }).then(function () { showToast('昵称已更新'); if (currentUser) { currentUser.nickname = v; updateUI(currentUser); } }).catch(function (err) { showToast(err.message); });
  });
  function loadAddresses() {
    api('GET', '/api/user/addresses').then(function (list) {
      var c = document.getElementById('addressList');
      if (!list || list.length === 0) { c.innerHTML = '<p class="text-muted">暂无收货地址</p>'; return; }
      c.innerHTML = list.map(function (a) {
        return '<div class="address-item"><strong>' + esc(a.receiver) + '</strong> ' + esc(a.phone) + '<br>' + esc(a.address) + (a.isDefault ? ' <span class="tag-default">默认</span>' : '') + '</div>';
      }).join('');
    }).catch(function () {});
  }
  document.getElementById('showAddressForm').addEventListener('click', function () {
    var w = document.getElementById('addressFormWrap');
    w.style.display = w.style.display === 'none' ? 'block' : 'none';
  });
  document.getElementById('saveAddress').addEventListener('click', function () {
    var r = document.getElementById('addrReceiver').value.trim(), p = document.getElementById('addrPhone').value.trim(), a = document.getElementById('addrAddress').value.trim();
    if (!r || !p || !a) { showToast('请填写完整地址信息'); return; }
    api('POST', '/api/user/addresses', { receiver: r, phone: p, address: a, isDefault: false }).then(function () { showToast('地址已添加'); loadAddresses(); document.getElementById('addressFormWrap').style.display = 'none'; }).catch(function (err) { showToast(err.message); });
  });

  // ===== Admin Stats =====
  function loadStats() {
    api('GET', '/api/admin/stats').then(function (d) {
      document.getElementById('statUsers').textContent = d.userCount;
      document.getElementById('statProducts').textContent = d.productCount;
      document.getElementById('statOrders').textContent = d.orderCount;
      document.getElementById('statRevenue').textContent = fmtPrice(d.totalRevenue || 0);
      document.getElementById('statPending').textContent = d.pendingCount;
      document.getElementById('statStock').textContent = d.totalStock;
    }).catch(function () {});
  }
  function loadHealth() {
    api('GET', '/api/admin/system-health').then(function (d) {
      var g = document.getElementById('healthGrid');
      var items = [
        { name: 'MySQL', status: d.mysql && d.mysql.status },
        { name: '缓存服务', status: d.redis && d.redis.status },
        { name: '消息队列', status: d.rabbitmq && d.rabbitmq.status }
      ];
      g.innerHTML = items.map(function (s) {
        var up = s.status === 'UP';
        return '<div class="health-item ' + (up ? 'up' : 'down') + '"><div class="health-dot"></div><span class="health-name">' + s.name + '</span><span class="health-status">' + (up ? '正常' : '离线') + '</span></div>';
      }).join('');
      var mem = d.jvmMemory || {};
      document.getElementById('healthInfo').textContent = 'JVM内存: ' + (mem.usedMB || 0) + 'MB / ' + (mem.maxMB || 0) + 'MB | 运行时间: ' + formatUptime(d.uptime || 0);
    }).catch(function () {});
  }

  // ===== Admin Products =====
  var adminTabMap = { products: 'adminProductsPanel', auction: 'adminAuctionPanel', orders: 'adminOrdersPanel', stress: 'adminStressPanel', enhance: 'adminEnhancePanel' };
  function activateAdminTab(tabName) {
    document.querySelectorAll('.admin-tab').forEach(function (x) { x.classList.remove('active'); });
    var activeTab = document.querySelector('.admin-tab[data-admin-tab="' + tabName + '"]');
    if (activeTab) activeTab.classList.add('active');
    document.querySelectorAll('.admin-panel').forEach(function (p) { p.classList.remove('active'); });
    var panel = document.getElementById(adminTabMap[tabName]);
    if (panel) panel.classList.add('active');
    if (tabName === 'orders') loadAdminOrders();
    if (tabName === 'auction') loadAdminAuctionProducts();
  }
  document.querySelectorAll('.admin-tab').forEach(function (t) {
    t.addEventListener('click', function () {
      activateAdminTab(t.getAttribute('data-admin-tab'));
    });
  });
  function fillAdminProductForm(p) {
    var f = document.getElementById('adminProductForm');
    f.querySelector('[name="id"]').value = p.id;
    f.querySelector('[name="name"]').value = p.name || '';
    f.querySelector('[name="imageUrl"]').value = p.imageUrl || '';
    f.querySelector('[name="stock"]').value = p.stock != null ? p.stock : 0;
    f.querySelector('[name="originalPrice"]').value = (p.originalPrice || 0) / 100;
    f.querySelector('[name="seckillPrice"]').value = (p.seckillPrice || 0) / 100;
    f.querySelector('[name="seckillStartTime"]').value = toDateTimeLocalValue(p.seckillStartTime);
    f.querySelector('[name="seckillEndTime"]').value = toDateTimeLocalValue(p.seckillEndTime);
    f.querySelector('[name="status"]').value = p.status != null ? p.status : 1;
    loadInventoryConfig(p.id);
    if (f.scrollIntoView) f.scrollIntoView({ behavior: 'smooth', block: 'start' });
    showToast('已加载商品，可直接修改信息和图片地址');
  }
  function openAdminProductEditor(productId) {
    var pid = parseInt(productId, 10);
    if (!pid || isNaN(pid)) return;
    if (!isAdminUser()) { showToast('请先使用管理员账号登录'); return; }
    showPage('admin');
    activateAdminTab('products');
    api('GET', '/api/products/' + pid).then(function (p) {
      fillAdminProductForm(p);
    }).catch(function (err) {
      showToast(err.message || '加载商品失败');
    });
  }
  function loadInventoryConfig(productId) {
    if (!productId) return;
    api('GET', '/api/admin/inventory/' + productId).then(function (cfg) {
      var lowInput = document.getElementById('inventoryLowThreshold');
      var qtyInput = document.getElementById('inventoryRestockQty');
      if (lowInput) lowInput.value = cfg.lowStockThreshold != null ? cfg.lowStockThreshold : '';
      if (qtyInput) qtyInput.value = cfg.restockQuantity != null ? cfg.restockQuantity : '';
    }).catch(function () {
      var lowInput = document.getElementById('inventoryLowThreshold');
      var qtyInput = document.getElementById('inventoryRestockQty');
      if (lowInput) lowInput.value = '';
      if (qtyInput) qtyInput.value = '';
    });
  }

  function loadAdminProducts() {
    api('GET', '/api/products').then(function (list) {
      var c = document.getElementById('adminProductsList');
      if (!list || list.length === 0) { c.innerHTML = '<p class="products-empty">暂无商品</p>'; return; }
      c.innerHTML = '<table class="data-table"><thead><tr><th>ID</th><th>名称</th><th>库存</th><th>秒杀价</th><th>原价</th><th>状态</th><th>操作</th></tr></thead><tbody>' +
        list.map(function (p) { return '<tr><td><strong>' + p.id + '</strong></td><td>' + esc(p.name) + '</td><td>' + p.stock + '</td><td>' + fmtPrice(p.seckillPrice || 0) + '</td><td>' + fmtPrice(p.originalPrice || 0) + '</td><td>' + (p.status === 1 ? '<span class="tag-up">上架</span>' : '<span class="tag-down">下架</span>') + '</td><td><button class="btn-small btn-edit-product" data-pid="' + p.id + '">编辑</button> <button class="btn-small btn-warmup" data-pid="' + p.id + '">预热</button></td></tr>'; }).join('') + '</tbody></table>';
      var sel = document.getElementById('stressProductSelect');
      if (sel) {
        sel.innerHTML = list.map(function (p) { return '<option value="' + p.id + '">ID: ' + p.id + ' - ' + esc(p.name) + '</option>'; }).join('');
        if (list.length > 0) { sel.value = list[0].id; var hid = document.getElementById('stressProductId'); if (hid) hid.value = list[0].id; }
      }
      var queueSel = document.getElementById('queueProcessProductSelect');
      if (queueSel) {
        queueSel.innerHTML = list.map(function (p) { return '<option value="' + p.id + '">' + esc(p.name) + '</option>'; }).join('');
      }
    }).catch(function () {});
  }
  document.getElementById('btnQueueProcess').addEventListener('click', function() {
    var sel = document.getElementById('queueProcessProductSelect');
    var batchEl = document.getElementById('queueProcessBatchSize');
    var pid = sel && sel.value ? parseInt(sel.value, 10) : null;
    var batch = batchEl && batchEl.value ? parseInt(batchEl.value, 10) : 5;
    if (!pid || isNaN(pid)) { showToast('请选择商品'); return; }
    if (isNaN(batch) || batch < 1) batch = 5;
    var btn = this;
    btn.disabled = true;
    api('POST', '/api/advanced/queue/' + pid + '/process', { batchSize: batch }).then(function(r) {
      btn.disabled = false;
      showToast(r.message || (r.processedCount != null ? '已放行 ' + r.processedCount + ' 人' : '操作完成'));
    }).catch(function(err) {
      btn.disabled = false;
      showToast(err.message || '操作失败');
    });
  });
  document.getElementById('stressProductSelect').addEventListener('change', function () { var h = document.getElementById('stressProductId'); if (h) h.value = this.value; });
  document.getElementById('adminProductsList').addEventListener('click', function (e) {
    var edit = e.target.closest('.btn-edit-product'), warm = e.target.closest('.btn-warmup');
    if (edit) {
      var pid = edit.getAttribute('data-pid');
      api('GET', '/api/products/' + pid).then(function (p) {
        fillAdminProductForm(p);
      });
    }
    if (warm) { api('POST', '/api/admin/products/' + warm.getAttribute('data-pid') + '/warmup').then(function () { showToast('缓存预热成功'); }).catch(function (err) { showToast(err.message); }); }
  });
  document.getElementById('adminProductForm').addEventListener('submit', function (e) {
    e.preventDefault();
    var f = this, id = f.querySelector('[name="id"]').value;
    var body = {
      name: f.querySelector('[name="name"]').value,
      imageUrl: f.querySelector('[name="imageUrl"]').value.trim(),
      stock: parseInt(f.querySelector('[name="stock"]').value),
      originalPrice: Math.round(parseFloat(f.querySelector('[name="originalPrice"]').value) * 100),
      seckillPrice: Math.round(parseFloat(f.querySelector('[name="seckillPrice"]').value) * 100),
      status: parseInt(f.querySelector('[name="status"]').value)
    };
    var st = f.querySelector('[name="seckillStartTime"]').value, et = f.querySelector('[name="seckillEndTime"]').value;
    if (st) body.seckillStartTime = new Date(st).toISOString();
    if (et) body.seckillEndTime = new Date(et).toISOString();

    // 先保存商品基本信息
    var savePromise = api(id ? 'PUT' : 'POST', id ? '/api/admin/products/' + id : '/api/admin/products', body);
    savePromise.then(function (saved) {
      var productId = saved && saved.id ? saved.id : (id || null);
      // 再保存库存预警配置（允许为空表示关闭）
      var lowInput = document.getElementById('inventoryLowThreshold');
      var qtyInput = document.getElementById('inventoryRestockQty');
      var lowVal = lowInput && lowInput.value ? parseInt(lowInput.value, 10) : 0;
      var qtyVal = qtyInput && qtyInput.value ? parseInt(qtyInput.value, 10) : 0;
      if (productId) {
        return api('POST', '/api/admin/inventory/' + productId, {
          lowStockThreshold: isNaN(lowVal) ? 0 : lowVal,
          restockQuantity: isNaN(qtyVal) ? 0 : qtyVal
        }).catch(function () {
          // 不阻塞主流程，记录失败提示即可
          showToast('商品已保存，但库存预警配置保存失败，请稍后重试');
        });
      }
    }).then(function () {
      showToast('保存成功');
      f.reset();
      f.querySelector('[name="id"]').value = '';
      var lowInput = document.getElementById('inventoryLowThreshold');
      var qtyInput = document.getElementById('inventoryRestockQty');
      if (lowInput) lowInput.value = '';
      if (qtyInput) qtyInput.value = '';
      loadAdminProducts();
      loadStats();
      reloadProductsView();
    }).catch(function (err) {
      showToast(err.message || '保存失败');
    });
  });
  function loadAdminOrders() {
    var filter = document.getElementById('adminOrderFilter').value;
    api('GET', '/api/admin/orders' + (filter ? '?payStatus=' + filter : '')).then(function (list) {
      var c = document.getElementById('adminOrdersList');
      if (!list || list.length === 0) { c.innerHTML = '<p class="products-empty">暂无订单</p>'; return; }
      c.innerHTML = '<table class="data-table"><thead><tr><th>订单号</th><th>用户</th><th>商品</th><th>数量</th><th>金额</th><th>状态</th><th>时间</th></tr></thead><tbody>' +
        list.map(function (o) { return '<tr><td class="td-mono">' + o.orderNo + '</td><td>' + o.userId + '</td><td>' + esc(o.productName || '') + '</td><td>' + o.quantity + '</td><td>' + fmtPrice(o.totalAmount || 0) + '</td><td>' + statusBadge(o.payStatus) + '</td><td>' + fmtTime(o.createdAt) + '</td></tr>'; }).join('') + '</tbody></table>';
    }).catch(function () {});
  }
  document.getElementById('adminOrderFilter').addEventListener('change', loadAdminOrders);

  function loadAdminAuctionProducts() {
    api('GET', '/api/auction/admin/products').then(function (list) {
      var c = document.getElementById('adminAuctionProductsList');
      if (!c) return;
      if (!list || list.length === 0) { c.innerHTML = '<p class="products-empty">暂无竞价商品，请在上方上架</p>'; return; }
      c.innerHTML = '<table class="data-table"><thead><tr><th>ID</th><th>名称</th><th>起拍价</th><th>结束时间</th><th>状态</th></tr></thead><tbody>' +
        list.map(function (p) {
          var endStr = p.endTime ? new Date(p.endTime).toLocaleString('zh-CN') : '-';
          return '<tr><td>' + p.id + '</td><td>' + esc(p.name) + '</td><td>' + fmtPrice(p.startPrice || 0) + '</td><td>' + endStr + '</td><td>' + (p.status === 'ACTIVE' ? '<span class="tag-up">竞价中</span>' : '<span class="tag-down">已结束</span>') + '</td></tr>';
        }).join('') + '</tbody></table>';
    }).catch(function () {});
  }
  document.getElementById('adminAuctionProductForm').addEventListener('submit', function (e) {
    e.preventDefault();
    var nameInput = document.getElementById('auctionProductName');
    var name = (nameInput && nameInput.value ? nameInput.value : '').trim();
    var startPriceEl = document.getElementById('auctionProductStartPrice');
    var startPriceYuan = parseFloat(startPriceEl && startPriceEl.value ? startPriceEl.value : 0);
    var descEl = document.getElementById('auctionProductDesc');
    var desc = (descEl && descEl.value ? descEl.value : '').trim();
    var endMinEl = document.getElementById('auctionProductEndMinutes');
    var endMinutes = parseInt(endMinEl && endMinEl.value ? endMinEl.value : 60, 10) || 60;
    if (!name || startPriceYuan <= 0) { showToast('请填写名称和起拍价'); return; }
    var startPrice = Math.round(startPriceYuan * 100);
    var endTime = Date.now() + endMinutes * 60 * 1000;
    api('POST', '/api/auction/admin/products', { name: name, description: desc || null, startPrice: startPrice, endTime: endTime }).then(function (r) {
      showToast(r.message || '上架成功');
      document.getElementById('auctionProductName').value = '';
      document.getElementById('auctionProductDesc').value = '';
      loadAdminAuctionProducts();
      initAuction();
    }).catch(function (err) { showToast(err.message); });
  });

  // ===== Stress Test =====
  document.getElementById('stressForm').addEventListener('submit', function (e) {
    e.preventDefault();
    var pidEl = document.getElementById('stressProductSelect');
    var pid = parseInt(pidEl && pidEl.value ? pidEl.value : document.getElementById('stressProductId').value);
    var cc = parseInt(document.getElementById('stressConcurrency').value);
    var c = document.getElementById('stressResult');
    c.innerHTML = '<div class="loading-indicator"><div class="spinner"></div><p>正在执行 ' + cc + ' 并发请求...</p></div>';
    api('POST', '/api/admin/stress', { productId: pid, concurrency: cc }).then(function (d) {
      var failReasonsHtml = '';
      if (d.failReasons && typeof d.failReasons === 'object') {
        var entries = Object.keys(d.failReasons).map(function (msg) { return esc(msg) + ': ' + d.failReasons[msg] + ' 次'; });
        if (entries.length) failReasonsHtml = '<div class="stress-fail-reasons"><h4>失败原因分布</h4><ul class="fail-reasons-list">' + entries.map(function (e) { return '<li>' + e + '</li>'; }).join('') + '</ul></div>';
      }
      var timeAdjustedNote = d.timeAdjusted ? '<div class="stress-time-note">✅ 已自动将秒杀时间设为当前有效，测试完成后已恢复原时间。</div>' : '';
      c.innerHTML =
        '<div class="stress-result-header"><h3>🔥 高并发压力测试结果</h3>' + timeAdjustedNote + '</div>' +
        '<div class="stress-big-metrics">' +
          '<div class="stress-big success"><span class="big-num">' + (d.successCount || 0) + '</span><span class="big-lbl">成功下单</span></div>' +
          '<div class="stress-big fail"><span class="big-num">' + (d.failCount || 0) + '</span><span class="big-lbl">失败</span></div>' +
          '<div class="stress-big warn"><span class="big-num">' + (d.repeatCount || 0) + '</span><span class="big-lbl">重复抢购</span></div>' +
          '<div class="stress-big"><span class="big-num">' + (d.successRate != null ? d.successRate.toFixed(1) : 0) + '%</span><span class="big-lbl">成功率</span></div>' +
          '<div class="stress-big"><span class="big-num">' + (d.qps ? d.qps.toFixed(0) : 0) + '</span><span class="big-lbl">每秒处理</span></div>' +
        '</div>' +
        failReasonsHtml +
        '<div class="stress-summary">' +
          '<div class="stress-stat"><span class="stress-val">' + d.concurrency + '</span><span class="stress-lbl">并发数</span></div>' +
          '<div class="stress-stat"><span class="stress-val">' + (d.completedCount != null ? d.completedCount : d.concurrency) + '</span><span class="stress-lbl">完成数</span></div>' +
          '<div class="stress-stat"><span class="stress-val">' + d.totalMs + 'ms</span><span class="stress-lbl">总耗时</span></div>' +
          '<div class="stress-stat success"><span class="stress-val">' + (d.successCount || 0) + '</span><span class="stress-lbl">成功</span></div>' +
          '<div class="stress-stat fail"><span class="stress-val">' + (d.failCount || 0) + '</span><span class="stress-lbl">失败</span></div>' +
          '<div class="stress-stat warn"><span class="stress-val">' + (d.repeatCount || 0) + '</span><span class="stress-lbl">重复</span></div>' +
          '<div class="stress-stat"><span class="stress-val">' + (d.qps ? d.qps.toFixed(1) : 0) + '</span><span class="stress-lbl">每秒处理</span></div>' +
        '</div>' +
        '<div class="stress-latency">' +
          '<h4>延迟分布 (μs)</h4>' +
          '<div class="latency-bars">' +
            '<div class="latency-row"><span>AVG</span><div class="latency-bar-wrap"><div class="latency-bar" style="width:' + pctOf(d.avgCostUs, d.maxUs) + '%"></div></div><span>' + fmtUs(d.avgCostUs) + '</span></div>' +
            '<div class="latency-row"><span>P50</span><div class="latency-bar-wrap"><div class="latency-bar" style="width:' + pctOf(d.p50Us, d.maxUs) + '%"></div></div><span>' + fmtUs(d.p50Us) + '</span></div>' +
            '<div class="latency-row"><span>P95</span><div class="latency-bar-wrap"><div class="latency-bar p95" style="width:' + pctOf(d.p95Us, d.maxUs) + '%"></div></div><span>' + fmtUs(d.p95Us) + '</span></div>' +
            '<div class="latency-row"><span>P99</span><div class="latency-bar-wrap"><div class="latency-bar p99" style="width:' + pctOf(d.p99Us, d.maxUs) + '%"></div></div><span>' + fmtUs(d.p99Us) + '</span></div>' +
            '<div class="latency-row"><span>MAX</span><div class="latency-bar-wrap"><div class="latency-bar max" style="width:100%"></div></div><span>' + fmtUs(d.maxUs) + '</span></div>' +
          '</div>' +
        '</div>' +
        (d.details && d.details.length ? '<div class="stress-details"><h4>请求明细 (前20条)</h4><table class="data-table"><thead><tr><th>虚拟用户</th><th>结果</th><th>耗时</th><th>消息</th></tr></thead><tbody>' +
          d.details.map(function (r) { return '<tr><td>' + r.userId + '</td><td>' + (r.success ? '<span class="status-badge paid">成功</span>' : '<span class="status-badge cancelled">失败</span>') + '</td><td class="td-mono">' + fmtUs(r.costUs) + '</td><td>' + esc(r.message || '') + '</td></tr>'; }).join('') +
          '</tbody></table></div>' : '');
    }).catch(function (err) { c.innerHTML = '<p class="form-error">' + esc(err.message) + '</p>'; });
  });
  function pctOf(v, max) { return max > 0 ? Math.min(100, ((v || 0) / max) * 100).toFixed(1) : 0; }
  function fmtUs(v) { if (!v) return '0μs'; if (v > 1000000) return (v / 1000000).toFixed(1) + 's'; if (v > 1000) return (v / 1000).toFixed(1) + 'ms'; return Math.round(v) + 'μs'; }

  // ===== Helpers =====
  function esc(s) { var d = document.createElement('div'); d.textContent = s || ''; return d.innerHTML; }
  function statusText(s) { return s === 'PENDING' ? '待支付' : s === 'PAID' ? '已支付' : s === 'CANCELLED' ? '已取消' : s || ''; }
  function statusBadge(s) { var cls = s === 'PENDING' ? 'pending' : s === 'PAID' ? 'paid' : 'cancelled'; return '<span class="status-badge ' + cls + '">' + statusText(s) + '</span>'; }
  function fmtTime(s) { if (!s) return ''; try { return new Date(s).toLocaleString('zh-CN'); } catch (e) { return s; } }
  function fmtTimeShort(s) { if (!s) return ''; try { var d = new Date(s); return (d.getMonth() + 1) + '/' + d.getDate() + ' ' + d.getHours() + ':' + (d.getMinutes() < 10 ? '0' : '') + d.getMinutes(); } catch (e) { return s; } }
  function toDateTimeLocalValue(s) {
    if (!s) return '';
    try {
      var d = new Date(s);
      if (isNaN(d.getTime())) return '';
      var pad = function (n) { return n < 10 ? '0' + n : '' + n; };
      return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) + 'T' + pad(d.getHours()) + ':' + pad(d.getMinutes());
    } catch (e) {
      return '';
    }
  }
  function formatUptime(sec) { var h = Math.floor(sec / 3600), m = Math.floor((sec % 3600) / 60); return h + '小时' + m + '分钟'; }

  // ===== Categories =====
  var currentCategoryId = '';
  function dedupeCategories(list) {
    if (!list || !list.length) return [];
    var seen = {};
    return list.filter(function (c) {
      var key = ((c && c.name) || '').trim().toLowerCase();
      if (!key) return false;
      if (seen[key]) return false;
      seen[key] = true;
      return true;
    });
  }
  function loadCategories() {
    api('GET', '/api/categories').then(function (list) {
      var nav = document.getElementById('categoryNav');
      if (!nav) return;
      list = dedupeCategories(list);
      var html = '<button class="category-btn' + (currentCategoryId === '' ? ' active' : '') + '" data-cid="">全部商品</button>';
      if (list && list.length) {
        html += list.map(function (c) {
          return '<button class="category-btn' + (currentCategoryId == c.id ? ' active' : '') + '" data-cid="' + c.id + '">' + (c.icon || '📁') + ' ' + esc(c.name) + '</button>';
        }).join('');
      }
      nav.innerHTML = html;
    }).catch(function () {});
  }
  document.getElementById('categoryNav').addEventListener('click', function (e) {
    var btn = e.target.closest('.category-btn');
    if (!btn) return;
    currentCategoryId = btn.getAttribute('data-cid') || '';
    document.querySelectorAll('.category-btn').forEach(function (b) { b.classList.toggle('active', b.getAttribute('data-cid') === currentCategoryId); });
    if (currentCategoryId) {
      api('GET', '/api/categories/' + currentCategoryId + '/products').then(function (list) {
        renderProducts(list);
      }).catch(function () { productsGrid.innerHTML = '<p class="products-empty">加载失败</p>'; });
    } else {
      loadProducts();
    }
  });

  function renderProducts(list) {
    renderProductCards(list);
  }

  // ===== Ranking =====
  var currentRankType = 'products';
  function loadRanking() {
    var c = document.getElementById('rankingContent');
    if (!c) return;
    c.innerHTML = '<p class="products-empty">加载中...</p>';
    var url = currentRankType === 'products' ? '/api/ranking/products' :
              currentRankType === 'seckill' ? '/api/ranking/users/seckill' : '/api/ranking/users/spend';
    api('GET', url + '?top=20').then(function (list) {
      if (!list || list.length === 0) { c.innerHTML = '<p class="products-empty">暂无数据</p>'; return; }
      if (currentRankType === 'products') {
        c.innerHTML = '<div class="ranking-list">' + list.map(function (item) {
          var medal = item.rank <= 3 ? ['🥇', '🥈', '🥉'][item.rank - 1] : '<span class="rank-num">' + item.rank + '</span>';
          return '<div class="ranking-item">' +
            '<div class="rank-medal">' + medal + '</div>' +
            '<div class="rank-info"><span class="rank-name">' + esc(item.productName || '商品#' + item.productId) + '</span>' +
            '<span class="rank-stat">销量: <strong>' + (item.salesCount || 0) + '</strong> 件</span></div>' +
            '<div class="rank-price">' + fmtPrice(item.seckillPrice || 0) + '</div></div>';
        }).join('') + '</div>';
      } else {
        c.innerHTML = '<div class="ranking-list">' + list.map(function (item) {
          var medal = item.rank <= 3 ? ['🥇', '🥈', '🥉'][item.rank - 1] : '<span class="rank-num">' + item.rank + '</span>';
          var stat = currentRankType === 'seckill' ? '秒杀 <strong>' + (item.seckillCount || 0) + '</strong> 次' : '消费 <strong>' + fmtPrice(item.totalSpend || 0) + '</strong>';
          return '<div class="ranking-item">' +
            '<div class="rank-medal">' + medal + '</div>' +
            '<div class="rank-info"><span class="rank-name">' + esc(item.nickname || item.userHint || '用户') + '</span>' +
            '<span class="rank-stat">' + stat + '</span></div>' +
            '<div class="rank-level">Lv.' + (item.level || 1) + '</div></div>';
        }).join('') + '</div>';
      }
    }).catch(function () { c.innerHTML = '<p class="products-empty">加载失败</p>'; });
  }
  document.querySelectorAll('.ranking-tab').forEach(function (t) {
    t.addEventListener('click', function () {
      document.querySelectorAll('.ranking-tab').forEach(function (x) { x.classList.remove('active'); });
      t.classList.add('active');
      currentRankType = t.getAttribute('data-rank');
      loadRanking();
    });
  });

  // ===== Coupons =====
  function loadCoupons() {
    var grid = document.getElementById('couponsGrid');
    var myList = document.getElementById('myCouponsList');
    var myTitle = document.getElementById('myCouponsTitle');
    if (!grid) return;

    // 加载可领取的优惠券
    api('GET', '/api/coupons').then(function (list) {
      if (!list || list.length === 0) {
        grid.innerHTML = '<p class="products-empty">暂无可领取的优惠券</p>';
      } else {
        grid.innerHTML = list.map(function (c) {
          var valueText = c.type === 'PERCENT' ? (c.value / 10).toFixed(1) + '折' : '¥' + (c.value / 100).toFixed(0);
          var minText = c.minAmount > 0 ? '满' + (c.minAmount / 100).toFixed(0) + '元可用' : '无门槛';
          return '<div class="coupon-card">' +
            '<div class="coupon-value">' + valueText + '</div>' +
            '<div class="coupon-info"><h4>' + esc(c.name) + '</h4><p class="coupon-condition">' + minText + '</p>' +
            '<p class="coupon-remain">剩余 ' + (c.remaining || 0) + ' 张</p></div>' +
            '<button class="btn-claim" data-cid="' + c.id + '">立即领取</button></div>';
        }).join('');
      }
    }).catch(function () { grid.innerHTML = '<p class="products-empty">加载失败</p>'; });

    // 加载我的优惠券
    if (getToken()) {
      myTitle.style.display = 'block';
      api('GET', '/api/user/coupons').then(function (list) {
        if (!list || list.length === 0) {
          myList.innerHTML = '<p class="products-empty">暂无优惠券</p>';
        } else {
          myList.innerHTML = '<div class="my-coupons-grid">' + list.map(function (uc) {
            var valueText = uc.couponType === 'PERCENT' ? ((uc.couponValue || 0) / 10).toFixed(1) + '折' : '¥' + ((uc.couponValue || 0) / 100).toFixed(0);
            var statusCls = uc.status === 'UNUSED' ? 'unused' : uc.status === 'USED' ? 'used' : 'expired';
            var statusText = uc.status === 'UNUSED' ? '未使用' : uc.status === 'USED' ? '已使用' : '已过期';
            return '<div class="my-coupon-card ' + statusCls + '">' +
              '<div class="coupon-value">' + valueText + '</div>' +
              '<div class="coupon-info"><h4>' + esc(uc.couponName || '优惠券') + '</h4>' +
              '<p class="coupon-status">' + statusText + '</p></div></div>';
          }).join('') + '</div>';
        }
      }).catch(function () { myList.innerHTML = '<p class="products-empty">加载失败</p>'; });
    } else {
      myTitle.style.display = 'none';
      myList.innerHTML = '';
    }
  }
  document.getElementById('couponsGrid').addEventListener('click', function (e) {
    var btn = e.target.closest('.btn-claim');
    if (!btn) return;
    if (!getToken()) { openAuth('login'); return; }
    var cid = btn.getAttribute('data-cid');
    btn.disabled = true; btn.textContent = '领取中...';
    api('POST', '/api/coupons/' + cid + '/claim').then(function (r) {
      showToast(r.message || '领取成功');
      loadCoupons();
    }).catch(function (err) {
      showToast(err.message);
      loadCoupons();
    });
  });

  // ===== 拼团（前端展示我的拼团 & 加入拼团）=====
  function formatGroupStatus(s) {
    if (s === 'PENDING') return '拼团中';
    if (s === 'SUCCESS') return '已成团';
    if (s === 'FAILED') return '已失败';
    return s || '';
  }

  function loadGroups() {
    var listEl = document.getElementById('groupList');
    if (!listEl) return;
    if (!getToken()) {
      listEl.innerHTML = '<p class="products-empty">请先登录后查看拼团记录。</p>';
      return;
    }
    listEl.innerHTML = '<p class="products-empty">加载中...</p>';
    api('GET', '/api/group/my').then(function (list) {
      if (!list || list.length === 0) {
        listEl.innerHTML = '<p class="products-empty">暂无拼团记录，先去秒杀专区选择一个商品「发起拼团」吧～</p>';
        return;
      }
      listEl.innerHTML = '<div class="group-cards">' + list.map(function (g) {
        var members = (g.memberIds || []).length;
        var badge = g.status === 'SUCCESS' ? 'success' : g.status === 'FAILED' ? 'failed' : 'pending';
        return '<div class="group-card">' +
          '<div class="group-header"><span class="group-id">拼团ID：' + g.id + '</span>' +
          '<span class="group-status group-status-' + badge + '">' + formatGroupStatus(g.status) + '</span></div>' +
          '<div class="group-body">' +
          '<p>商品ID：<strong>' + g.productId + '</strong></p>' +
          '<p>人数：<strong>' + g.joinedSize + '</strong> / ' + g.targetSize + '</p>' +
          '<p>截止时间：' + fmtTime(g.expireAt) + '</p>' +
          '<p>团员：' + (members > 0 ? members + ' 人' : '暂无') + '</p>' +
          '</div>' +
          '<div class="group-footer">' +
          '<button type="button" class="btn-small btn-copy-group" data-gid="' + g.id + '">复制ID</button>' +
          '</div>' +
          '</div>';
      }).join('') + '</div>';
    }).catch(function (err) {
      listEl.innerHTML = '<p class="products-empty">加载失败：' + esc(err.message || '') + '</p>';
    });
  }

  var groupListEl = document.getElementById('groupList');
  if (groupListEl) {
    groupListEl.addEventListener('click', function (e) {
      var btn = e.target.closest('.btn-copy-group');
      if (!btn) return;
      var gid = btn.getAttribute('data-gid') || '';
      if (!gid) return;
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(gid).then(function () {
          showToast('已复制拼团ID：' + gid);
        }).catch(function () {
          showToast('复制失败，请手动选择复制');
        });
      } else {
        showToast('请手动选择拼团ID复制：' + gid);
      }
    });
  }

  var groupJoinForm = document.getElementById('groupJoinForm');
  if (groupJoinForm) {
    groupJoinForm.addEventListener('submit', function (e) {
      e.preventDefault();
      if (!getToken()) { openAuth('login'); return; }
      var input = document.getElementById('groupJoinId');
      var gid = input && input.value ? parseInt(input.value, 10) : NaN;
      if (!gid || isNaN(gid)) {
        showToast('请输入正确的拼团ID');
        return;
      }
      var submitBtn = groupJoinForm.querySelector('button[type="submit"]');
      if (submitBtn) { submitBtn.disabled = true; submitBtn.textContent = '加入中...'; }
      api('POST', '/api/group/' + gid + '/join').then(function (r) {
        if (submitBtn) { submitBtn.disabled = false; submitBtn.textContent = '加入该拼团'; }
        if (r.success) {
          showToast(r.group && r.group.status === 'SUCCESS' ? '加入成功，拼团已成团！' : (r.message || '加入成功'));
          loadGroups();
        } else {
          showToast(r.message || '加入拼团失败');
        }
      }).catch(function (err) {
        if (submitBtn) { submitBtn.disabled = false; submitBtn.textContent = '加入该拼团'; }
        showToast(err.message || '加入拼团失败');
      });
    });
  }

  // ===== 高并发功能：点赞、评论/弹幕、库存进度 =====
  var currentShowcaseProductId = 1;
  var showcaseProductList = []; // 商品列表，用于下拉切换
  var lastCommentTimestamp = 0;
  var interactionPollTimer = null;
  var danmakuQueue = [];

  function applyShowcaseProduct(pid) {
    currentShowcaseProductId = pid;
    lastCommentTimestamp = 0;
    var nameEl = document.getElementById('showcaseProductName');
    if (nameEl) nameEl.textContent = '加载中...';
    document.getElementById('btnLike').setAttribute('data-pid', pid);
    loadLikeStatus();
    loadStockProgress();
    loadComments();
  }

  // 初始化高并发展示区：拉取商品列表、填充下拉框、默认选第一个
  function initConcurrencyShowcase() {
    api('GET', '/api/products').then(function (list) {
      if (!list || list.length === 0) return;
      showcaseProductList = list;
      var select = document.getElementById('showcaseProductSelect');
      if (!select) return;
      select.innerHTML = list.map(function (p) {
        return '<option value="' + p.id + '">' + esc(p.name) + '</option>';
      }).join('');
      // 默认展示列表中的第一个商品（与接口返回顺序一致，通常按 ID 或排序字段）
      currentShowcaseProductId = list[0].id;
      select.value = String(currentShowcaseProductId);
      document.getElementById('btnLike').setAttribute('data-pid', currentShowcaseProductId);
      loadLikeStatus();
      loadStockProgress();
      loadComments();
      startInteractionPoll();
    }).catch(function () {});

    document.getElementById('showcaseProductSelect').addEventListener('change', function () {
      var pid = parseInt(this.value, 10);
      if (isNaN(pid)) return;
      applyShowcaseProduct(pid);
    });
  }

  // ===== 点赞功能 =====
  function loadLikeStatus() {
    api('GET', '/api/interaction/like/' + currentShowcaseProductId).then(function (d) {
      updateLikeUI(d);
    }).catch(function () {});
  }

  function updateLikeUI(data) {
    var btn = document.getElementById('btnLike');
    var countEl = document.getElementById('likeCount');
    var likingEl = document.getElementById('likingIndicator');
    var likingCountEl = document.getElementById('likingCount');

    if (countEl) {
      var oldCount = parseInt(countEl.textContent) || 0;
      var newCount = data.likeCount || 0;
      countEl.textContent = newCount;
      if (newCount !== oldCount) {
        countEl.style.animation = 'none';
        countEl.offsetHeight; // trigger reflow
        countEl.style.animation = 'countPulse 0.3s ease';
      }
    }

    if (btn) {
      if (data.hasLiked) {
        btn.classList.add('liked');
        btn.querySelector('span:last-child').textContent = '已点赞';
      } else {
        btn.classList.remove('liked');
        btn.querySelector('span:last-child').textContent = '点赞';
      }
    }

    if (likingEl && likingCountEl) {
      var likingCount = data.likingCount || 0;
      if (likingCount > 0) {
        likingCountEl.textContent = likingCount;
        likingEl.style.display = 'flex';
      } else {
        likingEl.style.display = 'none';
      }
    }
  }

  document.getElementById('btnLike').addEventListener('click', function () {
    var btn = this;
    var pid = parseInt(btn.getAttribute('data-pid'));
    if (!getToken()) { openAuth('login'); return; }

    var isLiked = btn.classList.contains('liked');
    var method = isLiked ? 'DELETE' : 'POST';

    btn.disabled = true;
    api(method, '/api/interaction/like/' + pid).then(function (r) {
      btn.disabled = false;
      if (r.success) {
        showToast(r.message);
        loadLikeStatus();
      } else {
        showToast(r.message || '操作失败');
      }
    }).catch(function (err) {
      btn.disabled = false;
      showToast(err.message);
    });
  });

  // ===== 评论/弹幕功能 =====
  function loadComments() {
    api('GET', '/api/interaction/comments/' + currentShowcaseProductId + '?limit=50').then(function (d) {
      renderComments(d.comments || []);
      updateCommentCount(d.totalCount || 0);
      if (d.comments && d.comments.length > 0) {
        lastCommentTimestamp = d.comments[0].timestamp || 0;
      }
    }).catch(function () {});
  }

  function renderComments(comments) {
    var list = document.getElementById('commentList');
    if (!list) return;
    if (!comments || comments.length === 0) {
      list.innerHTML = '<p class="products-empty" style="padding: 1rem;">暂无评论，快来抢沙发！</p>';
      return;
    }
    list.innerHTML = comments.map(function (c) {
      var avatar = (c.nickname || '匿名').charAt(0).toUpperCase();
      var time = fmtTimeShort(new Date(c.timestamp).toISOString());
      return '<div class="comment-item">' +
        '<div class="comment-avatar">' + avatar + '</div>' +
        '<div class="comment-body">' +
        '<div class="comment-nickname">' + esc(c.nickname || '匿名用户') + '</div>' +
        '<div class="comment-content">' + esc(c.content) + '</div>' +
        '<div class="comment-time">' + time + '</div>' +
        '</div></div>';
    }).join('');
  }

  function updateCommentCount(count) {
    var badge = document.getElementById('commentCountBadge');
    if (badge) badge.textContent = count + ' 条';
  }

  function addNewComment(comment) {
    var list = document.getElementById('commentList');
    if (!list) return;
    // 移除空状态提示
    var empty = list.querySelector('.products-empty');
    if (empty) empty.remove();

    var avatar = (comment.nickname || '匿名').charAt(0).toUpperCase();
    var time = fmtTimeShort(new Date(comment.timestamp).toISOString());
    var html = '<div class="comment-item">' +
      '<div class="comment-avatar">' + avatar + '</div>' +
      '<div class="comment-body">' +
      '<div class="comment-nickname">' + esc(comment.nickname || '匿名用户') + '</div>' +
      '<div class="comment-content">' + esc(comment.content) + '</div>' +
      '<div class="comment-time">' + time + '</div>' +
      '</div></div>';
    list.insertAdjacentHTML('afterbegin', html);

    // 添加弹幕
    addDanmaku(comment.nickname, comment.content);
  }

  document.getElementById('btnSendComment').addEventListener('click', sendComment);
  document.getElementById('commentInput').addEventListener('keydown', function (e) {
    if (e.key === 'Enter') sendComment();
  });

  function sendComment() {
    var input = document.getElementById('commentInput');
    var content = input.value.trim();
    if (!content) { showToast('请输入评论内容'); return; }
    if (!getToken()) { openAuth('login'); return; }

    var btn = document.getElementById('btnSendComment');
    btn.disabled = true;
    btn.textContent = '发送中...';

    api('POST', '/api/interaction/comment/' + currentShowcaseProductId, {
      content: content,
      nickname: currentUser ? currentUser.nickname : null
    }).then(function (r) {
      btn.disabled = false;
      btn.textContent = '发送';
      if (r.success) {
        input.value = '';
        if (r.comment) {
          addNewComment(r.comment);
          lastCommentTimestamp = r.comment.timestamp;
        } else {
          addDanmaku(currentUser ? (currentUser.nickname || '用户') : '用户', content);
        }
        updateCommentCount(r.totalCount || 0);
        showToast('评论成功');
      } else {
        showToast(r.message || '评论失败');
      }
    }).catch(function (err) {
      btn.disabled = false;
      btn.textContent = '发送';
      showToast(err.message);
    });
  }

  // ===== 弹幕效果（从右侧飘入，横穿到左侧消失）=====
  function addDanmaku(nickname, content) {
    var container = document.getElementById('danmakuContainer');
    if (!container) return;

    var item = document.createElement('div');
    item.className = 'danmaku-item';
    item.innerHTML = '<span class="danmaku-user">' + esc(nickname || '匿名') + '：</span>' + esc(content);

    var top = Math.random() * 120 + 10;
    item.style.top = top + 'px';
    item.style.left = '100%';

    var duration = 10 + Math.random() * 4;
    item.style.animationDuration = duration + 's';

    container.appendChild(item);

    setTimeout(function () {
      if (item.parentNode) item.parentNode.removeChild(item);
    }, duration * 1000);
  }

  // 弹幕演示：循环播放样本弹幕，让弹幕效果明显可见
  var danmakuSampleIndex = 0;
  var danmakuLoopTimer = null;
  function initDanmaku() {
    var sampleDanmaku = [
      { nickname: '秒杀达人', content: '这个价格太划算了！' },
      { nickname: '购物狂', content: '抢到了！开心~' },
      { nickname: '剁手党', content: '库存还有吗？' },
      { nickname: '老用户', content: '每次秒杀都很给力' },
      { nickname: '新手', content: '第一次参加秒杀' },
      { nickname: '路人甲', content: '弹幕飘过～' },
      { nickname: '省钱小能手', content: '已下单，坐等收货' },
      { nickname: '熬夜党', content: '半夜秒杀太刺激了' },
      { nickname: '好评用户', content: '上次买的很好用' },
      { nickname: '新来的', content: '发条评论试试弹幕' }
    ];
    function fireOne() {
      var d = sampleDanmaku[danmakuSampleIndex % sampleDanmaku.length];
      danmakuSampleIndex++;
      addDanmaku(d.nickname, d.content);
    }
    fireOne();
    fireOne();
    fireOne();
    if (danmakuLoopTimer) clearInterval(danmakuLoopTimer);
    danmakuLoopTimer = setInterval(fireOne, 2500 + Math.random() * 2000);
  }

  // ===== 库存进度条 =====
  function loadStockProgress() {
    api('GET', '/api/interaction/progress/' + currentShowcaseProductId).then(function (d) {
      updateStockProgressUI(d);
    }).catch(function () {});
  }

  function updateStockProgressUI(data) {
    var bar = document.getElementById('stockProgressBar');
    var text = document.getElementById('stockProgressText');
    var soldEl = document.getElementById('soldCountDisplay');
    var totalEl = document.getElementById('totalStockDisplay');
    var alertEl = document.getElementById('stockAlert');
    var nameEl = document.getElementById('showcaseProductName');

    if (!bar || !text) return;

    var pct = data.progressPct || 0;
    var status = data.status || 'normal';

    bar.style.width = pct + '%';
    text.textContent = pct.toFixed(1) + '%';

    bar.className = 'stock-progress-bar ' + status;

    if (soldEl) soldEl.textContent = data.soldCount || 0;
    if (totalEl) totalEl.textContent = data.initialStock || 0;
    if (nameEl) nameEl.textContent = data.productName || '加载中...';

    if (alertEl) {
      if (data.message && (status === 'warning' || status === 'critical')) {
        alertEl.textContent = data.message;
        alertEl.className = 'stock-progress-alert ' + status;
        alertEl.style.display = 'inline-block';
      } else {
        alertEl.style.display = 'none';
      }
    }
  }

  document.getElementById('btnGoSeckill').addEventListener('click', function (e) {
    e.preventDefault();
    showPage('products');
  });

  // ===== 轮询更新 =====
  function startInteractionPoll() {
    stopInteractionPoll();
    interactionPollTimer = setInterval(function () {
      // 更新点赞状态
      loadLikeStatus();
      // 更新库存进度
      loadStockProgress();
      // 获取新评论
      api('GET', '/api/interaction/comments/' + currentShowcaseProductId + '/latest?since=' + lastCommentTimestamp)
        .then(function (d) {
          if (d.comments && d.comments.length > 0) {
            d.comments.forEach(function (c) {
              addNewComment(c);
            });
            lastCommentTimestamp = d.timestamp || Date.now();
          }
          updateCommentCount(d.totalCount || 0);
        }).catch(function () {});
    }, 3000);
  }

  function stopInteractionPoll() {
    if (interactionPollTimer) {
      clearInterval(interactionPollTimer);
      interactionPollTimer = null;
    }
  }

  // ===== 高级高并发场景：抢红包、排队、竞价 =====
  var currentRedpacketId = null;
  var currentQueueProductId = null;
  var currentAuctionProductId = null;
  var advancedPollTimer = null;

  // 场景选项卡切换
  document.querySelectorAll('.scenario-tab').forEach(function(tab) {
    tab.addEventListener('click', function() {
      document.querySelectorAll('.scenario-tab').forEach(function(t) { t.classList.remove('active'); });
      document.querySelectorAll('.scenario-content').forEach(function(c) { c.classList.remove('active'); });
      this.classList.add('active');
      var scenario = this.getAttribute('data-scenario');
      var content = document.getElementById('scenario' + scenario.charAt(0).toUpperCase() + scenario.slice(1));
      if (content) content.classList.add('active');
    });
  });

  // ===== 抢红包功能 =====
  function loadRedpacketStatus() {
    if (!currentRedpacketId) {
      // 尝试从后端获取活跃红包列表
      api('GET', '/api/advanced/redpacket/active').then(function(d) {
        if (d.success && d.packets && d.packets.length > 0) {
          currentRedpacketId = d.packets[0].packetId;
          loadRedpacketStatus();
        } else {
          updateRedpacketUI({ exists: false });
        }
      }).catch(function() {
        updateRedpacketUI({ exists: false });
      });
      return;
    }
    api('GET', '/api/advanced/redpacket/' + currentRedpacketId + '/status').then(function(d) {
      updateRedpacketUI(d);
    }).catch(function() {});
  }

  function updateRedpacketUI(data) {
    var statusEl = document.getElementById('redpacketStatus');
    var remainCountEl = document.getElementById('redpacketRemainCount');
    var remainAmountEl = document.getElementById('redpacketRemainAmount');
    var grabbedCountEl = document.getElementById('redpacketGrabbedCount');
    var recordsEl = document.getElementById('redpacketRecords');
    var btn = document.getElementById('btnGrabRedpacket');

    if (!data.exists) {
      if (statusEl) statusEl.textContent = '等待开始';
      if (btn) { btn.disabled = true; btn.textContent = '暂无红包'; }
      return;
    }

    if (remainCountEl) remainCountEl.textContent = data.remainCount || 0;
    if (remainAmountEl) remainAmountEl.textContent = '¥' + ((data.remainAmount || 0) / 100).toFixed(2);
    if (grabbedCountEl) grabbedCountEl.textContent = data.grabbedCount || 0;

    if (data.remainCount > 0) {
      if (statusEl) statusEl.textContent = '进行中';
      if (btn) { btn.disabled = false; btn.textContent = '🎉 抢红包'; }
    } else {
      if (statusEl) statusEl.textContent = '已抢完';
      if (btn) { btn.disabled = true; btn.textContent = '红包已抢完'; }
    }

    // 渲染抢红包记录
    if (recordsEl && data.records && data.records.length > 0) {
      recordsEl.innerHTML = data.records.map(function(r) {
        return '<div class="redpacket-record"><span>' + esc(r.nickname) + '</span><span class="redpacket-record-amount">¥' + (r.amount / 100).toFixed(2) + '</span></div>';
      }).join('');
    }
  }

  // 管理员在前端发放红包
  var btnCreateRedpacket = document.getElementById('btnCreateRedpacket');
  if (btnCreateRedpacket) {
    btnCreateRedpacket.addEventListener('click', function() {
      if (!getToken()) { openAuth('login'); return; }
      var amountEl = document.getElementById('redpacketAmount');
      var countEl = document.getElementById('redpacketCount');
      var amountYuan = parseFloat(amountEl && amountEl.value ? amountEl.value : 100);
      var count = parseInt(countEl && countEl.value ? countEl.value : 20, 10);
      if (isNaN(amountYuan) || amountYuan <= 0 || isNaN(count) || count <= 0) {
        showToast('请填写正确的金额和个数');
        return;
      }
      var totalAmount = Math.round(amountYuan * 100);
      if (totalAmount < count) {
        showToast('总金额（元）过小，至少需要 ' + (count / 100).toFixed(2) + ' 元');
        return;
      }
      btnCreateRedpacket.disabled = true;
      btnCreateRedpacket.textContent = '发放中...';
      api('POST', '/api/advanced/redpacket/create', { totalAmount: totalAmount, count: count }).then(function(r) {
        btnCreateRedpacket.disabled = false;
        btnCreateRedpacket.textContent = '发放红包';
        if (r.success && r.packetId) {
          currentRedpacketId = r.packetId;
          showToast('红包已发放，快来抢！');
          loadRedpacketStatus();
        } else {
          showToast(r.message || '创建红包失败');
        }
      }).catch(function(err) {
        btnCreateRedpacket.disabled = false;
        btnCreateRedpacket.textContent = '发放红包';
        showToast(err.message || '发放失败');
      });
    });
  }

  document.getElementById('btnGrabRedpacket').addEventListener('click', function() {
    if (!getToken()) { openAuth('login'); return; }
    if (!currentRedpacketId) {
      showToast('暂无红包，请管理员先发放红包');
      return;
    }
    var btn = this;
    btn.disabled = true;
    btn.textContent = '抢夺中...';
    api('POST', '/api/advanced/redpacket/' + currentRedpacketId + '/grab').then(function(r) {
      btn.disabled = false;
      if (r.success) {
        showToast(r.message);
        btn.textContent = '🎊 已抢到';
      } else {
        showToast(r.message || '抢红包失败');
        btn.textContent = '🎉 抢红包';
      }
      loadRedpacketStatus();
    }).catch(function(err) {
      btn.disabled = false;
      btn.textContent = '🎉 抢红包';
      showToast(err.message);
    });
  });

  // ===== 排队购：选择秒杀商品排队，轮到后以秒杀价购买 =====
  function loadQueueStatus() {
    if (!currentQueueProductId) return;
    api('GET', '/api/advanced/queue/' + currentQueueProductId + '/status').then(function(d) {
      updateQueueUI(d);
    }).catch(function() {});
  }

  function updateQueueUI(data) {
    var positionEl = document.getElementById('queuePosition');
    var labelEl = document.getElementById('queuePositionLabel');
    var waitTimeEl = document.getElementById('queueWaitTime');
    var totalEl = document.getElementById('queueTotalWaiting');
    var joinBtn = document.getElementById('btnJoinQueue');
    var leaveBtn = document.getElementById('btnLeaveQueue');
    var purchaseBtn = document.getElementById('btnQueuePurchase');

    if (totalEl) totalEl.textContent = data.totalWaiting || 0;

    if (data.status === 'processing') {
      if (positionEl) positionEl.textContent = '✓';
      if (labelEl) labelEl.textContent = '轮到您了！';
      if (waitTimeEl) waitTimeEl.textContent = '可在此以秒杀价购买 1 件';
      if (joinBtn) joinBtn.disabled = true;
      if (leaveBtn) leaveBtn.disabled = false;
      if (purchaseBtn) { purchaseBtn.style.display = 'inline-block'; purchaseBtn.disabled = false; }
    } else if (data.status === 'waiting') {
      if (positionEl) positionEl.textContent = data.position || '-';
      if (labelEl) labelEl.textContent = '前面还有 ' + ((data.position || 1) - 1) + ' 人';
      if (waitTimeEl) waitTimeEl.textContent = '预计等待 ' + (data.estimatedWaitTime || 0) + ' 秒';
      if (joinBtn) { joinBtn.disabled = true; joinBtn.textContent = '排队中...'; }
      if (leaveBtn) leaveBtn.disabled = false;
      if (purchaseBtn) purchaseBtn.style.display = 'none';
    } else {
      if (positionEl) positionEl.textContent = '-';
      if (labelEl) labelEl.textContent = '您尚未排队';
      if (waitTimeEl) waitTimeEl.textContent = '';
      if (joinBtn) { joinBtn.disabled = false; joinBtn.textContent = '加入排队'; }
      if (leaveBtn) leaveBtn.disabled = true;
      if (purchaseBtn) purchaseBtn.style.display = 'none';
    }

    // 更新排队可视化
    updateQueueVisual(data.totalWaiting || 0, data.position || 0);
  }

  function updateQueueVisual(total, myPosition) {
    var visual = document.getElementById('queueVisual');
    if (!visual) return;
    var html = '';
    var showCount = Math.min(total + 1, 10);
    for (var i = 0; i < showCount; i++) {
      var cls = 'queue-person ';
      if (i === 0) cls += 'processing';
      else if (myPosition > 0 && i === myPosition) cls += 'you';
      else cls += 'waiting';
      html += '<div class="' + cls + '">' + (i === 0 ? '🏃' : (myPosition > 0 && i === myPosition ? '🙋' : '👤')) + '</div>';
    }
    if (total > 10) html += '<div class="queue-person waiting">...</div>';
    visual.innerHTML = html;
  }

  document.getElementById('btnJoinQueue').addEventListener('click', function() {
    if (!getToken()) { openAuth('login'); return; }
    var btn = this;
    btn.disabled = true;
    api('POST', '/api/advanced/queue/' + currentQueueProductId + '/join').then(function(r) {
      if (r.success) {
        showToast(r.message);
        loadQueueStatus();
      } else {
        showToast(r.message || '加入排队失败');
        btn.disabled = false;
      }
    }).catch(function(err) {
      btn.disabled = false;
      showToast(err.message);
    });
  });

  document.getElementById('btnLeaveQueue').addEventListener('click', function() {
    if (!getToken()) return;
    api('DELETE', '/api/advanced/queue/' + currentQueueProductId + '/leave').then(function(r) {
      showToast(r.message || '已离开');
      loadQueueStatus();
    }).catch(function(err) { showToast(err.message); });
  });

  document.getElementById('btnQueuePurchase').addEventListener('click', function() {
    if (!getToken()) { openAuth('login'); return; }
    if (!currentQueueProductId) return;
    var btn = this;
    btn.disabled = true;
    api('POST', '/api/advanced/queue/' + currentQueueProductId + '/purchase').then(function(r) {
      if (r.success) {
        showToast(r.message || '购买成功');
        loadQueueStatus();
        showPage('orders');
      } else {
        showToast(r.message || '购买失败');
        btn.disabled = false;
      }
    }).catch(function(err) {
      showToast(err.message || '购买失败');
      btn.disabled = false;
    });
  });

  function initQueue() {
    api('GET', '/api/products').then(function(list) {
      var select = document.getElementById('queueProductSelect');
      var nameEl = document.getElementById('queueProductName');
      if (!select) return;
      if (!list || list.length === 0) {
        select.innerHTML = '<option value="">暂无秒杀商品，请先上架</option>';
        currentQueueProductId = null;
        if (nameEl) nameEl.textContent = '-';
        return;
      }
      select.innerHTML = list.map(function(p) {
        return '<option value="' + p.id + '" data-name="' + esc(p.name) + '">' + esc(p.name) + '</option>';
      }).join('');
      currentQueueProductId = list[0].id;
      select.value = String(currentQueueProductId);
      if (nameEl) nameEl.textContent = list[0].name || '-';
      select.onchange = function() {
        var pid = parseInt(this.value, 10);
        if (isNaN(pid)) return;
        currentQueueProductId = pid;
        var opt = this.options[this.selectedIndex];
        if (nameEl && opt) nameEl.textContent = opt.getAttribute('data-name') || opt.textContent || '-';
        loadQueueStatus();
      };
      loadQueueStatus();
    }).catch(function() {
      var select = document.getElementById('queueProductSelect');
      if (select) select.innerHTML = '<option value="">加载失败</option>';
      currentQueueProductId = null;
    });
  }

  // ===== 竞价功能（独立竞价商品、结束时间、到期自动结束、最高出价者付款）=====
  var auctionCountdownTimer = null;

  function loadAuctionStatus() {
    if (!currentAuctionProductId) return;
    api('GET', '/api/auction/products/' + currentAuctionProductId + '/status').then(function(d) {
      updateAuctionUI(d);
    }).catch(function(err) {
      showToast(err.message || '获取竞价状态失败');
    });
  }

  function formatCountdown(ms) {
    if (ms <= 0) return '已结束';
    var s = Math.floor(ms / 1000);
    var m = Math.floor(s / 60);
    var h = Math.floor(m / 60);
    s = s % 60;
    m = m % 60;
    if (h > 0) return h + ' 时 ' + m + ' 分 ' + s + ' 秒';
    if (m > 0) return m + ' 分 ' + s + ' 秒';
    return s + ' 秒';
  }

  function updateAuctionUI(data) {
    var priceEl = document.getElementById('auctionCurrentPrice');
    var bidCountEl = document.getElementById('auctionBidCount');
    var biddingCountEl = document.getElementById('auctionBiddingCount');
    var recordsEl = document.getElementById('auctionRecords');
    var liveBadge = document.getElementById('auctionLiveBadge');
    var btn = document.getElementById('btnPlaceBid');
    var nameEl = document.getElementById('currentAuctionProductName');
    var countdownEl = document.getElementById('auctionEndCountdown');
    var endedWrap = document.getElementById('auctionEndedWrap');
    var winnerPriceEl = document.getElementById('auctionWinnerPrice');
    var btnGoPay = document.getElementById('btnGoPayAuction');

    if (nameEl) nameEl.textContent = data.productName || '-';

    if (data.ended || !data.active) {
      if (auctionCountdownTimer) { clearInterval(auctionCountdownTimer); auctionCountdownTimer = null; }
      if (priceEl) priceEl.textContent = '¥' + ((data.currentPrice || data.startPrice || 0) / 100).toFixed(2);
      if (liveBadge) liveBadge.textContent = '已结束';
      if (btn) btn.disabled = true;
      if (endedWrap) endedWrap.style.display = 'block';
      if (countdownEl) countdownEl.textContent = '';
      var winPrice = data.currentPrice != null ? data.currentPrice : (data.highestBidPrice != null ? data.highestBidPrice : data.startPrice);
      if (winnerPriceEl) winnerPriceEl.textContent = '成交价 ¥' + ((winPrice || 0) / 100).toFixed(2);
      var isWinner = currentUser && (currentUser.id === data.highestBidderId || currentUser.userId === data.highestBidderId);
      if (btnGoPay) {
        btnGoPay.style.display = isWinner ? 'inline-block' : 'none';
        btnGoPay.href = '#';
        btnGoPay.onclick = function(e) { e.preventDefault(); showPage('orders'); };
      }
      if (recordsEl && data.records && data.records.length > 0) {
        recordsEl.innerHTML = data.records.map(function(r) {
          return '<div class="auction-record"><span class="auction-record-user">' + esc(r.nickname) + '</span><span class="auction-record-price">¥' + (r.price / 100).toFixed(2) + '</span></div>';
        }).join('');
      } else if (recordsEl) recordsEl.innerHTML = '<p class="products-empty" style="padding:0.5rem;font-size:0.85rem;">暂无出价记录</p>';
      return;
    }

    if (endedWrap) endedWrap.style.display = 'none';
    if (countdownEl && data.endTime) {
      function tick() {
        var left = data.endTime - Date.now();
        countdownEl.textContent = '距结束 ' + formatCountdown(left);
        if (left <= 0) loadAuctionStatus();
      }
      tick();
      if (auctionCountdownTimer) clearInterval(auctionCountdownTimer);
      auctionCountdownTimer = setInterval(tick, 1000);
    }

    var oldPrice = priceEl ? priceEl.textContent : '';
    var newPrice = '¥' + ((data.currentPrice || 0) / 100).toFixed(2);
    if (priceEl) {
      priceEl.textContent = newPrice;
      if (oldPrice !== newPrice && oldPrice !== '¥0.00') {
        priceEl.classList.add('updating');
        setTimeout(function() { priceEl.classList.remove('updating'); }, 500);
      }
    }
    if (bidCountEl) bidCountEl.textContent = data.bidCount || 0;
    if (biddingCountEl) biddingCountEl.textContent = data.biddingCount || 0;
    if (liveBadge) liveBadge.textContent = 'LIVE';
    if (btn) btn.disabled = false;

    if (recordsEl && data.records && data.records.length > 0) {
      recordsEl.innerHTML = data.records.map(function(r) {
        return '<div class="auction-record"><span class="auction-record-user">' + esc(r.nickname) + '</span><span class="auction-record-price">¥' + (r.price / 100).toFixed(2) + '</span></div>';
      }).join('');
    } else if (recordsEl) {
      recordsEl.innerHTML = '<p class="products-empty" style="padding:0.5rem;font-size:0.85rem;">暂无出价记录，快来出价</p>';
    }
  }

  document.getElementById('btnPlaceBid').addEventListener('click', function() {
    if (!getToken()) { openAuth('login'); return; }
    var input = document.getElementById('auctionBidInput');
    var bidYuan = parseFloat(input.value);
    if (isNaN(bidYuan) || bidYuan <= 0) { showToast('请输入有效的出价金额'); return; }
    var bidPrice = Math.round(bidYuan * 100);
    var btn = this;
    btn.disabled = true;
    btn.textContent = '出价中...';
    api('POST', '/api/auction/products/' + currentAuctionProductId + '/bid', { bidPrice: bidPrice }).then(function(r) {
      btn.disabled = false;
      btn.textContent = '出价';
      if (r.success) {
        showToast(r.message);
        input.value = '';
        loadAuctionStatus();
      } else {
        showToast(r.message || '出价失败');
      }
    }).catch(function(err) {
      btn.disabled = false;
      btn.textContent = '出价';
      showToast(err.message);
    });
  });

  // 初始化竞价：拉取「竞价商品」列表（与秒杀商品独立，由管理员上架）
  function initAuction() {
    api('GET', '/api/auction/products').then(function(list) {
      var select = document.getElementById('auctionProductSelect');
      if (!select) return;
      if (!list || list.length === 0) {
        select.innerHTML = '<option value="">暂无竞价商品，请管理员上架</option>';
        currentAuctionProductId = null;
        return;
      }
      select.innerHTML = list.map(function(p) {
        return '<option value="' + p.id + '">' + esc(p.name) + '</option>';
      }).join('');
      currentAuctionProductId = list[0].id;
      select.value = String(currentAuctionProductId);
      select.onchange = function() {
        var pid = parseInt(this.value, 10);
        if (isNaN(pid)) return;
        currentAuctionProductId = pid;
        var recordsEl = document.getElementById('auctionRecords');
        if (recordsEl) recordsEl.innerHTML = '<p class="products-empty" style="padding:0.5rem;font-size:0.85rem;">加载中...</p>';
        loadAuctionStatus();
      };
      loadAuctionStatus();
    }).catch(function() {
      var select = document.getElementById('auctionProductSelect');
      if (select) select.innerHTML = '<option value="">加载失败</option>';
    });
  }

  // 高级场景轮询
  function startAdvancedPoll() {
    stopAdvancedPoll();
    advancedPollTimer = setInterval(function() {
      loadRedpacketStatus();
      loadQueueStatus();
      loadAuctionStatus();
    }, 2000);
  }

  function stopAdvancedPoll() {
    if (advancedPollTimer) {
      clearInterval(advancedPollTimer);
      advancedPollTimer = null;
    }
  }

  // 初始化高级场景
  function initAdvancedScenarios() {
    initQueue();
    initAuction();
    startAdvancedPoll();
  }

  // ===== 高并发增强功能 =====
  // 初始化增强功能下拉框
  function initEnhanceSelects() {
    api('GET', '/api/products').then(function(list) {
      ['batchProductSelect', 'priceProductSelect', 'waitlistProductSelect'].forEach(function(id) {
        var sel = document.getElementById(id);
        if (!sel) return;
        if (!list || list.length === 0) {
          sel.innerHTML = '<option value="">暂无商品</option>';
        } else {
          sel.innerHTML = '<option value="">选择商品</option>' + list.map(function(p) {
            return '<option value="' + p.id + '">' + esc(p.name) + ' (ID:' + p.id + ')</option>';
          }).join('');
        }
      });
    }).catch(function() {});
  }

  // 库存分批释放
  document.getElementById('batchReleaseForm').addEventListener('submit', function(e) {
    e.preventDefault();
    var pid = parseInt(document.getElementById('batchProductSelect').value);
    var totalStock = parseInt(document.getElementById('batchTotalStock').value);
    var batchSize = parseInt(document.getElementById('batchSize').value);
    var interval = parseInt(document.getElementById('batchInterval').value);
    if (!pid) { showToast('请选择商品'); return; }
    api('POST', '/api/enhance/stock/' + pid + '/batch-config', {
      totalStock: totalStock, batchSize: batchSize, intervalSeconds: interval
    }).then(function(r) {
      showToast(r.message || '配置成功');
      loadBatchReleaseStatus(pid);
    }).catch(function(err) { showToast(err.message || '配置失败'); });
  });

  document.getElementById('btnReleaseNextBatch').addEventListener('click', function() {
    var pid = parseInt(document.getElementById('batchProductSelect').value);
    if (!pid) { showToast('请选择商品'); return; }
    api('POST', '/api/enhance/stock/' + pid + '/batch-release', {}).then(function(r) {
      showToast(r.message || '释放成功');
      loadBatchReleaseStatus(pid);
    }).catch(function(err) { showToast(err.message || '释放失败'); });
  });

  function loadBatchReleaseStatus(productId) {
    if (!productId) return;
    api('GET', '/api/enhance/stock/' + productId + '/batch-status').then(function(s) {
      var el = document.getElementById('batchReleaseStatus');
      if (!el) return;
      if (!s.configured) {
        el.innerHTML = '<p class="admin-hint">尚未配置分批释放</p>';
        return;
      }
      var html = '<div class="batch-status-card">' +
        '<div class="batch-progress"><span>释放进度: ' + s.progressPercent + '% (' + s.releasedCount + '/' + s.totalStock + ')</span>' +
        '<div class="progress-bar"><div style="width:' + s.progressPercent + '%"></div></div></div>' +
        '<p>当前批次: ' + s.currentBatch + '/' + s.batchCount + ' | 剩余待释放: ' + s.pendingCount + '</p>' +
        (s.nextReleaseTime ? '<p>下一批释放: ' + new Date(s.nextReleaseTime).toLocaleString() + '</p>' : '<p>所有批次已释放</p>') +
        '</div>';
      el.innerHTML = html;
    }).catch(function() {});
  }

  // AI动态定价
  document.getElementById('dynamicPriceForm').addEventListener('submit', function(e) {
    e.preventDefault();
    var pid = parseInt(document.getElementById('priceProductSelect').value);
    var maxAdj = parseInt(document.getElementById('maxAdjustment').value);
    if (!pid) { showToast('请选择商品'); return; }
    api('POST', '/api/enhance/price/' + pid + '/adjust', { maxAdjustmentPercent: maxAdj }).then(function(r) {
      showToast(r.message || '调价完成');
      var el = document.getElementById('dynamicPriceResult');
      if (el && r.success) {
        el.innerHTML = '<div class="price-result">' +
          '<p>基础价: ' + fmtPrice(r.basePrice || 0) + ' → 新价: ' + fmtPrice(r.newPrice || 0) + '</p>' +
          '<p>热度: ' + (r.heat || 0) + ' | 原因: ' + esc(r.reason || '') + '</p>' +
          '</div>';
      }
    }).catch(function(err) { showToast(err.message || '调价失败'); });
  });

  // 候补队列处理
  document.getElementById('waitlistProcessForm').addEventListener('submit', function(e) {
    e.preventDefault();
    var pid = parseInt(document.getElementById('waitlistProductSelect').value);
    var stock = parseInt(document.getElementById('waitlistStock').value);
    if (!pid) { showToast('请选择商品'); return; }
    api('POST', '/api/enhance/waitlist/' + pid + '/process', { availableStock: stock }).then(function(r) {
      showToast(r.message || '处理完成');
      var el = document.getElementById('waitlistResult');
      if (el && r.success) {
        el.innerHTML = '<div class="waitlist-result">' +
          '<p>处理人数: ' + (r.processedCount || 0) + ' | 成功下单: ' + (r.successCount || 0) + '</p>' +
          '</div>';
      }
    }).catch(function(err) { showToast(err.message || '处理失败'); });
  });

  // ===== Init =====
  if (getToken()) {
    api('GET', '/api/me').then(function (d) { if (d && d.phone) { setRole(d.role); updateUI({ id: d.userId, nickname: d.nickname, phone: d.phone, role: d.role }); } else { setToken(null); setRole(null); updateUI(null); } }).catch(function () { setToken(null); setRole(null); updateUI(null); });
  } else { updateUI(null); }
  loadLiveFeed();
  
  // 初始化高并发展示区
  setTimeout(function () {
    initConcurrencyShowcase();
    initDanmaku();
    initAdvancedScenarios();
    initEnhanceSelects();
  }, 500);
})();
