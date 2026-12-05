(function () {
    var app = document.getElementById('hostRoomApp');
    if (!app) return;

    var pin = app.dataset.pin;
    var csrf = app.dataset.csrf;
    var ctx = app.dataset.context || '';
    var currentState = null;
    var clockOffsetMs = 0;
    var lastStageKey = '';

    var el = {
        phaseBadge: document.getElementById('phaseBadge'),
        questionCounter: document.getElementById('questionCounter'),
        answerCounter: document.getElementById('answerCounter'),
        inlinePinMeta: document.getElementById('inlinePinMeta'),
        pauseBtn: document.getElementById('pauseToggleBtn'),
        lockBtn: document.getElementById('lockToggleBtn'),
        endBtn: document.getElementById('endRoomBtn'),
        pauseBanner: document.getElementById('hostPauseBanner'),
        resumeBannerBtn: document.getElementById('resumeBannerBtn'),
        err: document.getElementById('hostError'),
        lobbyPanel: document.getElementById('lobbyPanel'),
        lobbyCount: document.getElementById('lobbyCount'),
        lobbyPlayers: document.getElementById('lobbyPlayers'),
        startBtn: document.getElementById('startGameBtn'),
        questionPanel: document.getElementById('questionPanel'),
        qTypeBadge: document.getElementById('questionTypeBadge'),
        timerSec: document.getElementById('timerSeconds'),
        timerBar: document.getElementById('timerBar'),
        qPrompt: document.getElementById('questionPrompt'),
        qOptions: document.getElementById('hostOptionsGrid'),
        qAnswerMeta: document.getElementById('questionAnswerMeta'),
        revealNowBtn: document.getElementById('revealNowBtn'),
        revealPanel: document.getElementById('revealPanel'),
        revealCountdown: document.getElementById('revealCountdownText'),
        revealTimerBar: document.getElementById('revealTimerBar'),
        revealPrompt: document.getElementById('revealPrompt'),
        distBars: document.getElementById('distributionBars'),
        revealPauseBtn: document.getElementById('revealPauseBtn'),
        revealNextBtn: document.getElementById('revealNextBtn'),
        finishedPanel: document.getElementById('finishedPanel'),
        podium: document.getElementById('hostPodium'),
        boardBody: document.getElementById('leaderboardBody'),
        toast: document.getElementById('copyToast')
    };

    function postAction(action, params) {
        el.err.style.display = 'none';
        var body = new URLSearchParams(params || {});
        body.set('_csrf', csrf);
        return fetch(ctx + '/host/rooms/' + pin + '/' + action, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
                'Accept': 'application/json',
                'X-CSRF-Token': csrf
            },
            body: body.toString()
        }).then(function (r) {
            if (!r.ok) {
                return r.json().then(function (d) { throw new Error(d.error || 'Thao tác thất bại'); });
            }
        }).catch(function (e) {
            el.err.textContent = e.message;
            el.err.style.display = 'block';
        });
    }

    function showToast(msg) {
        if (!el.toast) return;
        el.toast.textContent = msg;
        el.toast.classList.add('show');
        window.setTimeout(function () {
            el.toast.classList.remove('show');
        }, 1800);
    }

    function copyPin() {
        if (navigator.clipboard && navigator.clipboard.writeText) {
            navigator.clipboard.writeText(pin).then(function () {
                showToast('Đã sao chép mã PIN: ' + pin);
            });
        } else {
            showToast('Mã PIN: ' + pin);
        }
    }

    function animatePanel(panel) {
        panel.classList.remove('stage-enter');
        void panel.offsetWidth;
        panel.classList.add('stage-enter');
    }

    function phaseLabel(state) {
        if (state.paused) return 'Đang tạm dừng';
        switch (state.phase) {
            case 'LOBBY': return 'Sảnh chờ';
            case 'QUESTION': return 'Đang hỏi';
            case 'REVEAL': return 'Xem đáp án';
            case 'FINISHED': return 'Hoàn tất';
            default: return state.phase;
        }
    }

    function typeLabel(t) {
        switch (t) {
            case 'SINGLE_CHOICE': return 'Chọn 1 đáp án';
            case 'TRUE_FALSE': return 'Đúng / Sai';
            case 'MULTI_SELECT': return 'Chọn nhiều đáp án';
            default: return t;
        }
    }

    function render(state) {
        currentState = state;
        clockOffsetMs = Date.now() - state.serverNowMs;
        var stageKey = state.phase + ':' + state.currentQuestionIndex;
        var stageChanged = stageKey !== lastStageKey;
        lastStageKey = stageKey;

        el.phaseBadge.textContent = phaseLabel(state);
        var qNum = state.currentQuestionIndex >= 0 ? (state.currentQuestionIndex + 1) : 0;
        var inRound = state.phase === 'QUESTION' || state.phase === 'REVEAL';
        el.questionCounter.style.display = inRound ? '' : 'none';
        el.answerCounter.style.display = state.phase === 'QUESTION' ? '' : 'none';
        if (el.inlinePinMeta) {
            el.inlinePinMeta.style.display = inRound ? '' : 'none';
        }
        el.questionCounter.textContent = 'Câu ' + qNum + ' / ' + state.totalQuestions;
        el.answerCounter.textContent = state.answeredCount + ' / ' + state.activePlayerCount + ' đã trả lời';

        var canPause = state.phase === 'QUESTION' || state.phase === 'REVEAL';
        el.pauseBtn.style.display = canPause ? '' : 'none';
        el.pauseBtn.textContent = state.paused ? 'Tiếp tục' : 'Tạm dừng';
        el.lockBtn.textContent = state.locked ? 'Mở khóa' : 'Khóa phòng';
        el.lockBtn.style.display = state.phase === 'FINISHED' ? 'none' : '';
        el.endBtn.style.display = state.phase === 'FINISHED' ? 'none' : '';
        el.pauseBanner.classList.toggle('open', state.paused);

        el.lobbyPanel.style.display = state.phase === 'LOBBY' ? '' : 'none';
        el.questionPanel.style.display = state.phase === 'QUESTION' ? '' : 'none';
        el.revealPanel.style.display = state.phase === 'REVEAL' ? '' : 'none';
        el.finishedPanel.style.display = state.phase === 'FINISHED' ? '' : 'none';

        if (state.phase === 'LOBBY') {
            if (stageChanged) animatePanel(el.lobbyPanel);
            renderLobby(state);
        } else if (state.phase === 'QUESTION' && state.currentQuestion) {
            if (stageChanged) animatePanel(el.questionPanel);
            renderQuestion(state, stageChanged);
        } else if (state.phase === 'REVEAL' && state.currentQuestion) {
            if (stageChanged) animatePanel(el.revealPanel);
            renderReveal(state, stageChanged);
        } else if (state.phase === 'FINISHED') {
            if (stageChanged) animatePanel(el.finishedPanel);
            renderFinished(state);
        }
        updateTimers();
    }

    function renderLobby(state) {
        el.lobbyCount.textContent = String(state.activePlayerCount);
        el.startBtn.disabled = state.activePlayerCount < 1;
        el.lobbyPlayers.innerHTML = '';
        state.players.forEach(function (p) {
            var chip = document.createElement('span');
            chip.className = 'player-chip';
            var name = document.createElement('span');
            name.textContent = p.nickname;
            var kick = document.createElement('button');
            kick.type = 'button';
            kick.className = 'chip-kick';
            kick.textContent = '×';
            kick.title = 'Mời ra khỏi phòng';
            kick.addEventListener('click', function () {
                postAction('kick', { playerId: p.playerId });
            });
            chip.appendChild(name);
            chip.appendChild(kick);
            el.lobbyPlayers.appendChild(chip);
        });
    }

    function renderQuestion(state, stageChanged) {
        var q = state.currentQuestion;
        el.qTypeBadge.textContent = typeLabel(q.type);
        el.qPrompt.textContent = q.prompt;
        if (stageChanged || el.qOptions.children.length !== q.optionLabels.length) {
            el.qOptions.innerHTML = '';
            q.optionLabels.forEach(function (label, idx) {
                var tile = document.createElement('div');
                tile.className = 'option-tile option-tone-' + (idx % 4) + (stageChanged ? ' animate-in' : '');
                tile.style.setProperty('--i', String(idx));
                var key = document.createElement('span');
                key.className = 'opt-key';
                key.textContent = String.fromCharCode(65 + idx);
                var txt = document.createElement('span');
                txt.className = 'opt-text';
                txt.textContent = label;
                tile.appendChild(key);
                tile.appendChild(txt);
                el.qOptions.appendChild(tile);
            });
        }
    }

    function renderReveal(state, stageChanged) {
        var q = state.currentQuestion;
        el.revealPrompt.textContent = q.prompt;
        el.revealPauseBtn.textContent = state.paused ? 'Tiếp tục' : 'Tạm dừng';
        var isLast = state.currentQuestionIndex + 1 >= state.totalQuestions;
        el.revealNextBtn.textContent = isLast ? 'Xem xếp hạng ngay' : 'Sang câu tiếp ngay';

        if (!stageChanged && el.distBars.children.length === q.optionLabels.length) {
            return;
        }
        var total = 0;
        q.optionCounts.forEach(function (c) { total += c; });
        el.distBars.innerHTML = '';
        q.optionLabels.forEach(function (label, idx) {
            var count = q.optionCounts[idx] || 0;
            var isCorrect = q.correctOptionIndices.indexOf(idx) >= 0;
            var pct = total > 0 ? Math.round((count * 100) / total) : 0;

            var row = document.createElement('div');
            row.className = 'bar-row';
            var lbl = document.createElement('div');
            lbl.textContent = (isCorrect ? '✓ ' : '') + String.fromCharCode(65 + idx) + '. ' + label;
            lbl.style.fontWeight = isCorrect ? '700' : '400';

            var track = document.createElement('div');
            track.className = 'bar-track';
            var fill = document.createElement('div');
            fill.className = 'bar-fill' + (isCorrect ? ' correct' : '');
            track.appendChild(fill);
            requestAnimationFrame(function () {
                fill.style.width = pct + '%';
            });

            var num = document.createElement('div');
            num.textContent = count + ' (' + pct + '%)';

            row.appendChild(lbl);
            row.appendChild(track);
            row.appendChild(num);
            el.distBars.appendChild(row);
        });
    }

    function renderFinished(state) {
        renderPodium(el.podium, state.players);
        el.boardBody.innerHTML = '';
        state.players.forEach(function (p) {
            var tr = document.createElement('tr');
            ['#' + p.rank, p.nickname, p.score + ' đ', String(p.correctCount), String(p.streak)].forEach(function (val) {
                var td = document.createElement('td');
                td.textContent = val;
                tr.appendChild(td);
            });
            el.boardBody.appendChild(tr);
        });
    }

    function renderPodium(target, players) {
        target.innerHTML = '';
        if (!players || players.length === 0) return;
        var order = [1, 0, 2];
        order.forEach(function (idx) {
            if (idx >= players.length) return;
            var p = players[idx];
            var card = document.createElement('div');
            card.className = 'podium-card podium-rank-' + p.rank;

            var medal = document.createElement('div');
            medal.className = 'podium-medal';
            medal.textContent = '#' + p.rank;

            var name = document.createElement('div');
            name.style.fontWeight = '700';
            name.textContent = p.nickname;

            var score = document.createElement('div');
            score.className = 'muted';
            score.style.fontSize = '0.92rem';
            score.textContent = p.score + ' điểm';

            card.appendChild(medal);
            card.appendChild(name);
            card.appendChild(score);
            target.appendChild(card);
        });
    }

    function updateTimers() {
        if (!currentState) return;
        var remainMs = currentState.paused
            ? currentState.pausedRemainingMs
            : Math.max(0, currentState.phaseEndsAtMs - (Date.now() - clockOffsetMs));
        var totalMs = Math.max(1, currentState.phaseDurationMs || 1);
        var pct = Math.min(100, Math.max(0, (remainMs * 100) / totalMs));
        var sec = Math.ceil(remainMs / 1000);

        if (currentState.phase === 'QUESTION') {
            el.timerSec.textContent = currentState.paused ? ('Tạm dừng · ' + sec + 's') : (sec + 's');
            el.timerBar.style.width = pct + '%';
            el.timerBar.classList.toggle('paused', currentState.paused);
            el.timerBar.classList.toggle('low', !currentState.paused && remainMs <= 5000);
        } else if (currentState.phase === 'REVEAL') {
            var isLast = currentState.currentQuestionIndex + 1 >= currentState.totalQuestions;
            if (currentState.paused) {
                el.revealCountdown.textContent = 'Đang tạm dừng (' + sec + 's còn lại)';
            } else {
                el.revealCountdown.textContent = isLast
                    ? ('Tự động tổng kết sau ' + sec + 's...')
                    : ('Sang câu tiếp theo sau ' + sec + 's...');
            }
            el.revealTimerBar.style.width = pct + '%';
            el.revealTimerBar.classList.toggle('paused', currentState.paused);
        }
    }

    el.startBtn.addEventListener('click', function () {
        el.startBtn.disabled = true;
        postAction('start').finally(function () {
            el.startBtn.disabled = !currentState || currentState.phase !== 'LOBBY' || currentState.activePlayerCount < 1;
        });
    });
    el.revealNowBtn.addEventListener('click', function () { postAction('reveal'); });
    el.revealNextBtn.addEventListener('click', function () { postAction('next'); });
    var togglePause = function () {
        postAction(currentState && currentState.paused ? 'resume' : 'pause');
    };
    el.pauseBtn.addEventListener('click', togglePause);
    el.revealPauseBtn.addEventListener('click', togglePause);
    el.resumeBannerBtn.addEventListener('click', function () { postAction('resume'); });
    el.lockBtn.addEventListener('click', function () {
        postAction('lock', { locked: String(currentState ? !currentState.locked : true) });
    });
    el.endBtn.addEventListener('click', function () {
        if (confirm('Bạn chắc chắn muốn kết thúc phòng thi ngay?')) {
            postAction('end');
        }
    });
    document.getElementById('copyPinInlineBtn').addEventListener('click', copyPin);
    document.getElementById('copyPinBannerBtn').addEventListener('click', copyPin);

    var lastVersion = -1;
    var pollStopped = false;
    var activeAbort = null;
    var pollTimer = null;

    function schedulePoll(delayMs) {
        if (pollStopped) return;
        if (pollTimer) window.clearTimeout(pollTimer);
        pollTimer = window.setTimeout(pollState, delayMs);
    }

    function pollState() {
        if (pollStopped) return;
        activeAbort = typeof AbortController !== 'undefined' ? new AbortController() : null;
        var url = ctx + '/api/rooms/' + pin + '/state?role=host' + (lastVersion >= 0 ? '&since=' + lastVersion : '');
        fetch(url, {
            method: 'GET',
            cache: 'no-store',
            credentials: 'same-origin',
            headers: { 'Accept': 'application/json' },
            signal: activeAbort ? activeAbort.signal : undefined
        }).then(function (r) {
            if (r.status === 204) {
                schedulePoll(0);
                return null;
            }
            if (r.status === 401 || r.status === 403 || r.status === 404) {
                pollStopped = true;
                return r.json().catch(function () { return {}; }).then(function (d) {
                    el.err.textContent = (d && d.error) || 'Không thể đồng bộ trạng thái phòng';
                    el.err.style.display = 'block';
                    return null;
                });
            }
            if (!r.ok) throw new Error('HTTP ' + r.status);
            return r.json();
        }).then(function (payload) {
            if (!payload || pollStopped) return;
            if (payload.state) {
                if (typeof payload.version === 'number') {
                    lastVersion = payload.version;
                }
                render(payload.state);
            }
            schedulePoll(0);
        }).catch(function (e) {
            if (pollStopped || (e && e.name === 'AbortError')) return;
            schedulePoll(1200);
        });
    }

    window.addEventListener('pagehide', function () {
        pollStopped = true;
        if (pollTimer) window.clearTimeout(pollTimer);
        if (activeAbort) activeAbort.abort();
    });

    pollState();
    setInterval(updateTimers, 120);
})();
