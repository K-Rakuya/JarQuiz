(function () {
    var app = document.getElementById('playerRoomApp');
    if (!app) return;

    var pin = app.dataset.pin;
    var ctx = app.dataset.context || '';
    var currentState = null;
    var clockOffsetMs = 0;
    var selectedIndices = [];
    var submitting = false;

    var el = {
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
        revealOptions: document.getElementById('pRevealOptions'),
        board: document.getElementById('pLeaderboard'),
        boardTitle: document.getElementById('pBoardTitle'),
        myRank: document.getElementById('pMyRank'),
        boardBody: document.getElementById('pBoardBody'),
        finishedHome: document.getElementById('pFinishedHome')
    };

    function submitAnswer(indices) {
        if (!currentState || !currentState.currentQuestion || submitting) return;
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
                renderQuestion(currentState);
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
        currentState = state;
        clockOffsetMs = Date.now() - state.serverNowMs;
        el.score.textContent = state.score + ' đ';
        el.streak.textContent = 'Chuỗi: ' + state.streak;

        el.lobby.style.display = state.phase === 'LOBBY' ? '' : 'none';
        el.question.style.display = state.phase === 'QUESTION' ? '' : 'none';
        el.reveal.style.display = state.phase === 'REVEAL' ? '' : 'none';
        el.board.style.display = (state.phase === 'LEADERBOARD' || state.phase === 'FINISHED') ? '' : 'none';

        if (state.phase === 'QUESTION' && state.currentQuestion) {
            renderQuestion(state);
        } else if (state.phase === 'REVEAL' && state.currentQuestion) {
            renderReveal(state);
        } else if (state.phase === 'LEADERBOARD' || state.phase === 'FINISHED') {
            renderBoard(state);
        }
    }

    function renderQuestion(state) {
        var q = state.currentQuestion;
        var isMulti = q.type === 'MULTI_SELECT';
        el.qNum.textContent = 'Câu ' + (q.index + 1) + ' / ' + state.totalQuestions;
        el.prompt.textContent = q.prompt;
        el.hint.textContent = isMulti ? 'Chọn tất cả đáp án đúng rồi bấm Gửi' : 'Chạm một đáp án để gửi ngay';
        el.submittedMsg.style.display = state.alreadySubmitted ? '' : 'none';
        el.submitMultiBtn.style.display = (isMulti && !state.alreadySubmitted) ? '' : 'none';
        el.submitMultiBtn.disabled = selectedIndices.length === 0;

        el.options.innerHTML = '';
        q.optionLabels.forEach(function (label, idx) {
            var btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'option-tile option-tone-' + (idx % 4);
            if (selectedIndices.indexOf(idx) >= 0) {
                btn.classList.add('selected');
            }
            if (state.alreadySubmitted) {
                btn.disabled = true;
                btn.classList.add('dimmed');
            }
            btn.textContent = String.fromCharCode(65 + idx) + '. ' + label;
            btn.addEventListener('click', function () {
                if (state.alreadySubmitted) return;
                if (isMulti) {
                    var pos = selectedIndices.indexOf(idx);
                    if (pos >= 0) selectedIndices.splice(pos, 1);
                    else selectedIndices.push(idx);
                    renderQuestion(state);
                } else {
                    selectedIndices = [idx];
                    submitAnswer([idx]);
                }
            });
            el.options.appendChild(btn);
        });
        updateTimer();
    }

    function renderReveal(state) {
        var q = state.currentQuestion;
        el.revealTitle.textContent = state.lastCorrect ? 'Chính xác!' : 'Chưa đúng rồi';
        el.revealTitle.style.color = state.lastCorrect ? 'var(--success)' : 'var(--danger)';
        el.revealPoints.textContent = state.lastCorrect
            ? ('+' + state.lastPointsAwarded + ' điểm (Tổng: ' + state.score + ' đ)')
            : ('+0 điểm (Tổng: ' + state.score + ' đ)');

        el.revealOptions.innerHTML = '';
        q.optionLabels.forEach(function (label, idx) {
            var isCorrect = (q.correctOptionIndices || []).indexOf(idx) >= 0;
            var wasChosen = (q.selectedIndices || []).indexOf(idx) >= 0;
            var tile = document.createElement('div');
            tile.className = 'option-tile option-tone-' + (idx % 4);
            if (isCorrect) tile.classList.add('correct-mark');
            else tile.classList.add('dimmed');
            tile.textContent = (isCorrect ? '✓ ' : '') + String.fromCharCode(65 + idx) + '. ' + label + (wasChosen ? ' (Bạn chọn)' : '');
            el.revealOptions.appendChild(tile);
        });
    }

    function renderBoard(state) {
        var finished = state.phase === 'FINISHED';
        el.boardTitle.textContent = finished ? 'Kết thúc phòng thi' : 'Bảng xếp hạng Top 5';
        el.myRank.textContent = 'Hạng của bạn: #' + state.rank + ' / ' + state.totalPlayers + ' · ' + state.score + ' đ';
        el.finishedHome.style.display = finished ? '' : 'none';
        el.boardBody.innerHTML = '';
        state.topLeaderboard.forEach(function (row) {
            var tr = document.createElement('tr');
            [ '#' + row.rank, row.nickname, row.score + ' đ' ].forEach(function (txt) {
                var td = document.createElement('td');
                td.textContent = txt;
                tr.appendChild(td);
            });
            el.boardBody.appendChild(tr);
        });
    }

    function updateTimer() {
        if (!currentState || currentState.phase !== 'QUESTION' || !currentState.currentQuestion) return;
        var remainMs = Math.max(0, currentState.questionEndsAtMs - (Date.now() - clockOffsetMs));
        var totalMs = currentState.currentQuestion.timeLimitSec * 1000;
        el.timerSec.textContent = Math.ceil(remainMs / 1000) + 's';
        el.timerBar.style.width = (totalMs > 0 ? Math.min(100, (remainMs * 100) / totalMs) : 0) + '%';
        if (remainMs <= 5000) el.timerBar.classList.add('low');
        else el.timerBar.classList.remove('low');
    }

    el.submitMultiBtn.addEventListener('click', function () {
        if (selectedIndices.length > 0) {
            submitAnswer(selectedIndices.slice());
        }
    });

    var es = new EventSource(ctx + '/api/rooms/' + pin + '/events');
    es.addEventListener('snapshot', function (e) { render(JSON.parse(e.data)); });
    es.addEventListener('phase', function (e) { render(JSON.parse(e.data)); });
    es.addEventListener('kicked', function (e) {
        var msg = JSON.parse(e.data).message || 'Bạn đã bị mời khỏi phòng';
        el.alert.textContent = msg;
        el.alert.style.display = 'block';
        el.lobby.style.display = 'none';
        el.question.style.display = 'none';
        el.reveal.style.display = 'none';
        el.board.style.display = 'none';
        es.close();
    });
    setInterval(updateTimer, 150);
})();
