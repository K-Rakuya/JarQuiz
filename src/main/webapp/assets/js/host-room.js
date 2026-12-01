(function () {
    var app = document.getElementById('hostRoomApp');
    if (!app) return;

    var pin = app.dataset.pin;
    var csrf = app.dataset.csrf;
    var ctx = app.dataset.context || '';
    var currentState = null;
    var clockOffsetMs = 0;

    var el = {
        phaseBadge: document.getElementById('phaseBadge'),
        questionCounter: document.getElementById('questionCounter'),
        answerCounter: document.getElementById('answerCounter'),
        lockBtn: document.getElementById('lockToggleBtn'),
        endBtn: document.getElementById('endRoomBtn'),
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
        revealPrompt: document.getElementById('revealPrompt'),
        distBars: document.getElementById('distributionBars'),
        revealNextBtn: document.getElementById('revealNextBtn'),
        boardPanel: document.getElementById('leaderboardPanel'),
        boardHeading: document.getElementById('leaderboardHeading'),
        boardBody: document.getElementById('leaderboardBody'),
        nextQBtn: document.getElementById('nextQuestionBtn'),
        reportsLinkBtn: document.getElementById('reportsLinkBtn')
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

    function phaseLabel(p) {
        switch (p) {
            case 'LOBBY': return 'Sảnh chờ';
            case 'QUESTION': return 'Đang hỏi';
            case 'REVEAL': return 'Công bố đáp án';
            case 'LEADERBOARD': return 'Bảng xếp hạng';
            case 'FINISHED': return 'Đã kết thúc';
            default: return p;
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
        el.phaseBadge.textContent = phaseLabel(state.phase);
        var qNum = state.currentQuestionIndex >= 0 ? (state.currentQuestionIndex + 1) : 0;
        el.questionCounter.textContent = 'Câu ' + qNum + ' / ' + state.totalQuestions;
        el.answerCounter.textContent = state.answeredCount + ' / ' + state.activePlayerCount + ' đã trả lời';

        el.lockBtn.textContent = state.locked ? 'Mở khóa phòng' : 'Khóa phòng';
        el.lockBtn.style.display = state.phase === 'FINISHED' ? 'none' : '';
        el.endBtn.style.display = state.phase === 'FINISHED' ? 'none' : '';

        el.lobbyPanel.style.display = state.phase === 'LOBBY' ? '' : 'none';
        el.questionPanel.style.display = state.phase === 'QUESTION' ? '' : 'none';
        el.revealPanel.style.display = state.phase === 'REVEAL' ? '' : 'none';
        el.boardPanel.style.display = (state.phase === 'LEADERBOARD' || state.phase === 'FINISHED') ? '' : 'none';

        if (state.phase === 'LOBBY') {
            renderLobby(state);
        } else if (state.phase === 'QUESTION' && state.currentQuestion) {
            renderQuestion(state);
        } else if (state.phase === 'REVEAL' && state.currentQuestion) {
            renderReveal(state);
        } else if (state.phase === 'LEADERBOARD' || state.phase === 'FINISHED') {
            renderLeaderboard(state);
        }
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

    function renderQuestion(state) {
        var q = state.currentQuestion;
        el.qTypeBadge.textContent = typeLabel(q.type);
        el.qPrompt.textContent = q.prompt;
        el.qAnswerMeta.textContent = state.answeredCount + ' / ' + state.activePlayerCount + ' người chơi đã nộp';
        el.qOptions.innerHTML = '';
        q.optionLabels.forEach(function (label, idx) {
            var tile = document.createElement('div');
            tile.className = 'option-tile option-tone-' + (idx % 4);
            tile.textContent = String.fromCharCode(65 + idx) + '. ' + label;
            el.qOptions.appendChild(tile);
        });
        updateTimer();
    }

    function renderReveal(state) {
        var q = state.currentQuestion;
        el.revealPrompt.textContent = q.prompt;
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
            fill.style.width = pct + '%';
            track.appendChild(fill);

            var num = document.createElement('div');
            num.textContent = count + ' (' + pct + '%)';

            row.appendChild(lbl);
            row.appendChild(track);
            row.appendChild(num);
            el.distBars.appendChild(row);
        });
        var isLast = state.currentQuestionIndex + 1 >= state.totalQuestions;
        el.revealNextBtn.textContent = isLast ? 'Tổng kết phòng thi' : 'Xem bảng xếp hạng';
    }

    function renderLeaderboard(state) {
        var finished = state.phase === 'FINISHED';
        el.boardHeading.textContent = finished ? 'Tổng kết bảng xếp hạng' : 'Bảng xếp hạng hiện tại';
        el.nextQBtn.style.display = finished ? 'none' : '';
        el.reportsLinkBtn.style.display = finished ? '' : 'none';
        el.boardBody.innerHTML = '';
        state.players.forEach(function (p) {
            var tr = document.createElement('tr');
            [ '#' + p.rank, p.nickname, p.score + ' đ', String(p.correctCount), String(p.streak) ].forEach(function (val) {
                var td = document.createElement('td');
                td.textContent = val;
                tr.appendChild(td);
            });
            el.boardBody.appendChild(tr);
        });
    }

    function updateTimer() {
        if (!currentState || currentState.phase !== 'QUESTION' || !currentState.currentQuestion) {
            return;
        }
        var approxServerNow = Date.now() - clockOffsetMs;
        var remainMs = Math.max(0, currentState.questionEndsAtMs - approxServerNow);
        var totalMs = currentState.currentQuestion.timeLimitSec * 1000;
        var pct = totalMs > 0 ? Math.min(100, (remainMs * 100) / totalMs) : 0;
        el.timerSec.textContent = Math.ceil(remainMs / 1000) + 's';
        el.timerBar.style.width = pct + '%';
        if (remainMs <= 5000) {
            el.timerBar.classList.add('low');
        } else {
            el.timerBar.classList.remove('low');
        }
    }

    el.startBtn.addEventListener('click', function () { postAction('start'); });
    el.revealNowBtn.addEventListener('click', function () { postAction('reveal'); });
    el.revealNextBtn.addEventListener('click', function () { postAction('next'); });
    el.nextQBtn.addEventListener('click', function () { postAction('next'); });
    el.lockBtn.addEventListener('click', function () {
        var nextLocked = currentState ? !currentState.locked : true;
        postAction('lock', { locked: String(nextLocked) });
    });
    el.endBtn.addEventListener('click', function () {
        if (confirm('Bạn chắc chắn muốn kết thúc phòng thi ngay?')) {
            postAction('end');
        }
    });

    var es = new EventSource(ctx + '/api/rooms/' + pin + '/events?role=host');
    es.addEventListener('snapshot', function (e) { render(JSON.parse(e.data)); });
    es.addEventListener('phase', function (e) { render(JSON.parse(e.data)); });
    setInterval(updateTimer, 150);
})();
