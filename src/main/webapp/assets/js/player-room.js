(function () {
    var app = document.getElementById('playerRoomApp');
    if (!app) return;

    var pin = app.dataset.pin;
    var ctx = app.dataset.context || '';
    var currentState = null;
    var clockOffsetMs = 0;
    var selectedIndices = [];
    var submitting = false;
    var lastStageKey = '';
    var lastScore = 0;

    var el = {
        pauseBanner: document.getElementById('playerPauseBanner'),
        alert: document.getElementById('playerStatusAlert'),
        score: document.getElementById('playerScoreBadge'),
        streak: document.getElementById('playerStreakBadge'),
        lobby: document.getElementById('pLobby'),
        question: document.getElementById('pQuestion'),
        qNum: document.getElementById('pQuestionNum'),
        timerSec: document.getElementById('pTimerSec'),
        timerBar: document.getElementById('pTimerBar'),
        prompt: document.getElementById('pPrompt'),
        hint: document.getElementById('pTypeHint'),
        options: document.getElementById('pOptions'),
        submitMultiBtn: document.getElementById('pSubmitMultiBtn'),
        submittedMsg: document.getElementById('pSubmittedMsg'),
        reveal: document.getElementById('pReveal'),
        revealTitle: document.getElementById('pRevealTitle'),
        revealPoints: document.getElementById('pRevealPoints'),
        revealCountdown: document.getElementById('pRevealCountdown'),
        revealOptions: document.getElementById('pRevealOptions'),
        finished: document.getElementById('pFinished'),
        myRank: document.getElementById('pMyRank'),
        podium: document.getElementById('pPodium'),
        boardBody: document.getElementById('pBoardBody')
    };

    function animatePanel(panel) {
        panel.classList.remove('stage-enter');
        void panel.offsetWidth;
        panel.classList.add('stage-enter');
    }

    function submitAnswer(indices) {
        if (!currentState || !currentState.currentQuestion || submitting || currentState.paused) return;
        submitting = true;
        el.alert.style.display = 'none';

        var body = new URLSearchParams();
        body.set('questionIndex', String(currentState.currentQuestion.index));
        indices.forEach(function (idx) { body.append('selected', String(idx)); });

        fetch(ctx + '/api/play/' + pin + '/answer', {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body: body.toString()
        }).then(function (r) {
            return r.json().then(function (d) {
                if (!r.ok) throw new Error(d.error || 'Không thể gửi câu trả lời');
                return d;
            });
        }).then(function () {
            if (currentState) {
                currentState.alreadySubmitted = true;
                renderQuestion(currentState, false);
            }
        }).catch(function (e) {
            el.alert.textContent = e.message;
            el.alert.style.display = 'block';
        }).finally(function () {
            submitting = false;
        });
    }

    function render(state) {
        if (!currentState || currentState.currentQuestionIndex !== state.currentQuestionIndex) {
            selectedIndices = [];
        }
        var stageKey = state.phase + ':' + state.currentQuestionIndex;
        var stageChanged = stageKey !== lastStageKey;
        lastStageKey = stageKey;

        currentState = state;
        clockOffsetMs = Date.now() - state.serverNowMs;
        el.score.style.display = state.phase === 'LOBBY' ? 'none' : '';
        el.score.textContent = state.score + ' đ';
        if (state.score > lastScore) {
            el.score.classList.remove('score-pop');
            void el.score.offsetWidth;
            el.score.classList.add('score-pop');
        }
        lastScore = state.score;
        el.streak.style.display = state.streak >= 2 ? '' : 'none';
        el.streak.textContent = 'Chuỗi: ' + state.streak;
        el.pauseBanner.classList.toggle('open', state.paused);

        el.lobby.style.display = state.phase === 'LOBBY' ? '' : 'none';
        el.question.style.display = state.phase === 'QUESTION' ? '' : 'none';
        el.reveal.style.display = state.phase === 'REVEAL' ? '' : 'none';
        el.finished.style.display = state.phase === 'FINISHED' ? '' : 'none';

        if (state.phase === 'LOBBY' && stageChanged) {
            animatePanel(el.lobby);
        } else if (state.phase === 'QUESTION' && state.currentQuestion) {
            if (stageChanged) animatePanel(el.question);
            renderQuestion(state, stageChanged);
        } else if (state.phase === 'REVEAL' && state.currentQuestion) {
            if (stageChanged) animatePanel(el.reveal);
            renderReveal(state);
        } else if (state.phase === 'FINISHED') {
            if (stageChanged) animatePanel(el.finished);
            renderFinished(state);
        }
        updateTimers();
    }

    function buildOptionTile(idx, label, animate) {
        var btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'option-tile option-tone-' + (idx % 4) + (animate ? ' animate-in' : '');
        btn.style.setProperty('--i', String(idx));
        var key = document.createElement('span');
        key.className = 'opt-key';
        key.textContent = String.fromCharCode(65 + idx);
        var txt = document.createElement('span');
        txt.className = 'opt-text';
        txt.textContent = label;
        btn.appendChild(key);
        btn.appendChild(txt);
        return btn;
    }

    function renderQuestion(state, stageChanged) {
        var q = state.currentQuestion;
        var isMulti = q.type === 'MULTI_SELECT';
        var lockedInput = state.alreadySubmitted || state.paused;
        el.qNum.textContent = 'Câu ' + (q.index + 1) + ' / ' + state.totalQuestions;
        el.prompt.textContent = q.prompt;
        el.hint.textContent = isMulti ? 'Chọn tất cả đáp án đúng rồi bấm Gửi' : 'Chạm một đáp án để gửi ngay';
        el.submittedMsg.style.display = state.alreadySubmitted ? '' : 'none';
        el.submitMultiBtn.style.display = (isMulti && !state.alreadySubmitted) ? '' : 'none';
        el.submitMultiBtn.disabled = lockedInput || selectedIndices.length === 0;

        el.options.innerHTML = '';
        q.optionLabels.forEach(function (label, idx) {
            var btn = buildOptionTile(idx, label, stageChanged);
            if (selectedIndices.indexOf(idx) >= 0) {
                btn.classList.add('selected');
            }
            if (lockedInput) {
                btn.disabled = true;
                btn.classList.add('dimmed');
            }
            btn.addEventListener('click', function () {
                if (state.alreadySubmitted || state.paused) return;
                if (isMulti) {
                    var pos = selectedIndices.indexOf(idx);
                    if (pos >= 0) selectedIndices.splice(pos, 1);
                    else selectedIndices.push(idx);
                    renderQuestion(state, false);
                } else {
                    selectedIndices = [idx];
                    submitAnswer([idx]);
                }
            });
            el.options.appendChild(btn);
        });
    }

    function renderReveal(state) {
        var q = state.currentQuestion;
        el.revealTitle.textContent = state.lastCorrect ? 'Chính xác!' : 'Chưa đúng rồi';
        el.revealTitle.style.color = state.lastCorrect ? 'var(--success)' : 'var(--danger)';
        el.revealPoints.textContent = state.lastCorrect
            ? ('+' + state.lastPointsAwarded + ' điểm')
            : 'Chưa có điểm cho câu này';

        el.revealOptions.innerHTML = '';
        q.optionLabels.forEach(function (label, idx) {
            var isCorrect = (q.correctOptionIndices || []).indexOf(idx) >= 0;
            var wasChosen = (q.selectedIndices || []).indexOf(idx) >= 0;
            var tile = buildOptionTile(idx, label + (wasChosen ? ' · Bạn chọn' : ''), false);
            tile.disabled = true;
            if (isCorrect) tile.classList.add('correct-mark');
            else tile.classList.add('dimmed');
            el.revealOptions.appendChild(tile);
        });
    }

    function renderFinished(state) {
        el.myRank.textContent = 'Hạng của bạn: #' + state.rank + ' / ' + state.totalPlayers + ' · ' + state.score + ' điểm';
        renderPodium(el.podium, state.topLeaderboard);
        el.boardBody.innerHTML = '';
        state.topLeaderboard.forEach(function (row) {
            var tr = document.createElement('tr');
            ['#' + row.rank, row.nickname, row.score + ' đ'].forEach(function (txt) {
                var td = document.createElement('td');
                td.textContent = txt;
                tr.appendChild(td);
            });
            el.boardBody.appendChild(tr);
        });
    }

    function renderPodium(target, players) {
        target.innerHTML = '';
        if (!players || players.length === 0) return;
        [1, 0, 2].forEach(function (idx) {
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
            score.style.fontSize = '0.9rem';
            score.textContent = p.score + ' đ';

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
        var sec = Math.ceil(remainMs / 1000);

        if (currentState.phase === 'QUESTION') {
            el.timerSec.textContent = currentState.paused ? ('Tạm dừng · ' + sec + 's') : (sec + 's');
            el.timerBar.style.width = Math.min(100, Math.max(0, (remainMs * 100) / totalMs)) + '%';
            el.timerBar.classList.toggle('paused', currentState.paused);
            el.timerBar.classList.toggle('low', !currentState.paused && remainMs <= 5000);
        } else if (currentState.phase === 'REVEAL') {
            var isLast = currentState.currentQuestionIndex + 1 >= currentState.totalQuestions;
            if (currentState.paused) {
                el.revealCountdown.textContent = 'Đang tạm dừng...';
            } else {
                el.revealCountdown.textContent = isLast
                    ? ('Đang tổng kết bảng xếp hạng sau ' + sec + 's...')
                    : ('Chuẩn bị câu tiếp theo sau ' + sec + 's...');
            }
        }
    }

    el.submitMultiBtn.addEventListener('click', function () {
        if (selectedIndices.length > 0) {
            submitAnswer(selectedIndices.slice());
        }
    });

    var lastVersion = -1;
    var pollStopped = false;
    var activeAbort = null;
    var pollTimer = null;

    function showKicked(msg) {
        pollStopped = true;
        if (pollTimer) window.clearTimeout(pollTimer);
        if (activeAbort) activeAbort.abort();
        el.alert.textContent = msg || 'Bạn đã bị mời khỏi phòng';
        el.alert.style.display = 'block';
        el.lobby.style.display = 'none';
        el.question.style.display = 'none';
        el.reveal.style.display = 'none';
        el.finished.style.display = 'none';
    }

    function schedulePoll(delayMs) {
        if (pollStopped) return;
        if (pollTimer) window.clearTimeout(pollTimer);
        pollTimer = window.setTimeout(pollState, delayMs);
    }

    function pollState() {
        if (pollStopped) return;
        activeAbort = typeof AbortController !== 'undefined' ? new AbortController() : null;
        var url = ctx + '/api/rooms/' + pin + '/state' + (lastVersion >= 0 ? '?since=' + lastVersion : '');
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
            if (r.status === 403) {
                return r.json().catch(function () { return {}; }).then(function (d) {
                    showKicked((d && (d.message || d.error)) || 'Bạn đã bị mời khỏi phòng');
                    return null;
                });
            }
            if (r.status === 401 || r.status === 404) {
                pollStopped = true;
                el.alert.textContent = 'Phòng thi không còn tồn tại hoặc phiên đã hết hạn.';
                el.alert.style.display = 'block';
                return null;
            }
            if (!r.ok) throw new Error('HTTP ' + r.status);
            return r.json();
        }).then(function (payload) {
            if (!payload || pollStopped) return;
            if (payload.event === 'kicked') {
                showKicked(payload.data && payload.data.message);
                return;
            }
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
