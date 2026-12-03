(function () {
    var container = document.getElementById('questionsContainer');
    var countInput = document.getElementById('questionCount');
    var stickyCount = document.getElementById('stickyQuestionCount');
    var addBtn = document.getElementById('addQuestionBtn');
    if (!container || !countInput || !addBtn) {
        return;
    }

    function updateCorrectHighlights(card) {
        card.querySelectorAll('.opt-row').forEach(function (row) {
            var chk = row.querySelector('.q-correct');
            if (chk && chk.checked) {
                row.classList.add('is-correct');
            } else {
                row.classList.remove('is-correct');
            }
        });
    }

    function syncCardType(card) {
        var type = card.querySelector('.q-type').value;
        var isMulti = type === 'MULTI_SELECT';
        var isTf = type === 'TRUE_FALSE';
        var qIndex = card.getAttribute('data-q-index');
        var rows = card.querySelectorAll('.opt-row');

        rows.forEach(function (row, idx) {
            var input = row.querySelector('.q-opt');
            var check = row.querySelector('.q-correct');
            check.type = isMulti ? 'checkbox' : 'radio';
            check.name = 'q_' + qIndex + '_correct';
            check.value = String(idx);
            if (isTf && idx >= 2) {
                row.style.display = 'none';
                input.value = '';
                check.checked = false;
            } else {
                row.style.display = '';
            }
        });

        if (isTf) {
            var opt0 = rows[0].querySelector('.q-opt');
            var opt1 = rows[1].querySelector('.q-opt');
            if (!opt0.value.trim()) opt0.value = 'Đúng';
            if (!opt1.value.trim()) opt1.value = 'Sai';
            if (!rows[0].querySelector('.q-correct').checked && !rows[1].querySelector('.q-correct').checked) {
                rows[0].querySelector('.q-correct').checked = true;
            }
        }
        updateCorrectHighlights(card);
    }

    function reindexAll() {
        var cards = container.querySelectorAll('.question-card');
        countInput.value = String(cards.length);
        if (stickyCount) {
            stickyCount.textContent = String(cards.length);
        }
        cards.forEach(function (card, qIdx) {
            card.setAttribute('data-q-index', String(qIdx));
            card.querySelector('.q-heading').textContent = 'Câu hỏi #' + (qIdx + 1);
            card.querySelector('.q-type').name = 'q_' + qIdx + '_type';
            card.querySelector('.q-time').name = 'q_' + qIdx + '_time';
            card.querySelector('.q-points').name = 'q_' + qIdx + '_points';
            card.querySelector('.q-prompt').name = 'q_' + qIdx + '_prompt';
            card.querySelectorAll('.opt-row').forEach(function (row, oIdx) {
                row.querySelector('.q-opt').name = 'q_' + qIdx + '_opt_' + oIdx;
                row.querySelector('.q-correct').name = 'q_' + qIdx + '_correct';
            });
            syncCardType(card);
        });
    }

    function wireCard(card) {
        card.querySelector('.q-type').addEventListener('change', function () {
            syncCardType(card);
        });
        card.querySelectorAll('.q-correct').forEach(function (chk) {
            chk.addEventListener('change', function () {
                updateCorrectHighlights(card);
            });
        });
        var upBtn = card.querySelector('.move-up-btn');
        if (upBtn) {
            upBtn.addEventListener('click', function () {
                if (card.previousElementSibling) {
                    container.insertBefore(card, card.previousElementSibling);
                    reindexAll();
                }
            });
        }
        var downBtn = card.querySelector('.move-down-btn');
        if (downBtn) {
            downBtn.addEventListener('click', function () {
                if (card.nextElementSibling) {
                    container.insertBefore(card.nextElementSibling, card);
                    reindexAll();
                }
            });
        }
        card.querySelector('.remove-q-btn').addEventListener('click', function () {
            var cards = container.querySelectorAll('.question-card');
            if (cards.length <= 1) {
                alert('Bộ câu hỏi cần ít nhất 1 câu.');
                return;
            }
            card.remove();
            reindexAll();
        });
        syncCardType(card);
    }

    addBtn.addEventListener('click', function () {
        var first = container.querySelector('.question-card');
        var clone = first.cloneNode(true);
        clone.classList.add('stage-enter');
        clone.querySelector('.q-type').value = 'SINGLE_CHOICE';
        clone.querySelector('.q-time').value = '20';
        clone.querySelector('.q-points').value = '1000';
        clone.querySelector('.q-prompt').value = '';
        clone.querySelectorAll('.q-opt').forEach(function (inp) { inp.value = ''; });
        clone.querySelectorAll('.q-correct').forEach(function (chk, idx) { chk.checked = idx === 0; });
        container.appendChild(clone);
        wireCard(clone);
        reindexAll();
        clone.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    });

    container.querySelectorAll('.question-card').forEach(wireCard);
    reindexAll();
})();
