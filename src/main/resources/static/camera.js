"use strict";

// Live overlay of the solution on the camera picture. The heavy lifting (grid, digits, stabilising) is in
// scan.js and runs in the browser; the only thing sent to the server is the 81-character puzzle, once per
// puzzle (cached), to POST /api/solver.

(function () {
    const Scan = window.SudokuScan;
    const $ = (id) => document.getElementById(id);
    const video = $("video"), still = $("still"), overlay = $("overlay"), stage = $("stage");
    const statusLine = $("camera-status");
    const ctx = overlay.getContext("2d");

    const WORK_WIDTH = 480;          // frames are shrunk to this width for detection
    const DETECT_EVERY_MS = 150;     // grid tracking
    const READ_EVERY_MS = 1000;      // digit re-check once a puzzle is locked
    const LOST_AFTER_MS = 1500;      // keep the overlay this long when the grid disappears

    const work = document.createElement("canvas");
    const workCtx = work.getContext("2d", { willReadFrequently: true });

    let stream = null, source = null, running = false;
    let classify = null;
    let stabilizer = Scan.createStabilizer();
    let corners = null, lastSeen = 0, lastDetect = 0, lastRead = 0;
    let showSolution = true;
    let current = null;                    // { puzzle, solution } of the locked puzzle
    const solved = new Map();              // puzzle -> solution string, or null when it cannot be solved
    let pending = null;                    // puzzle being solved right now

    function say(text) { statusLine.textContent = text; }

    // ---- digit templates from the fonts of this device --------------------------------------------------

    function buildClassifier() {
        const size = Scan.CELL;
        const canvas = document.createElement("canvas");
        canvas.width = canvas.height = size;
        const c = canvas.getContext("2d", { willReadFrequently: true });
        const faces = [
            "sans-serif", "bold sans-serif", "serif", "bold serif", "monospace", "bold monospace",
            "Arial", "Georgia", "Verdana", "Times New Roman", "Courier New",
        ];
        return Scan.buildClassifier((digit, variant) => {
            const face = faces[variant];
            c.fillStyle = "#fff";
            c.fillRect(0, 0, size, size);
            c.fillStyle = "#000";
            c.textAlign = "center";
            c.textBaseline = "middle";
            c.font = `${face.startsWith("bold") ? "bold " : ""}34px ${face.replace("bold ", "")}`;
            c.fillText(String(digit), size / 2, size / 2 + 2);
            return Scan.toGray(c.getImageData(0, 0, size, size).data, size, size);
        }, faces.length);
    }

    // ---- camera -------------------------------------------------------------------------------------------

    async function startCamera() {
        if (!window.isSecureContext || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
            say("Ta przeglądarka nie udostępnia kamery na tej stronie (potrzebny jest https albo localhost). Możesz wczytać zdjęcie.");
            return;
        }
        say("Czekam na zgodę na użycie kamery…");
        try {
            stream = await navigator.mediaDevices.getUserMedia({
                video: { facingMode: { ideal: "environment" }, width: { ideal: 1280 }, height: { ideal: 720 } },
                audio: false,
            });
        } catch (error) {
            say(cameraErrorText(error));
            return;
        }
        video.srcObject = stream;
        try { await video.play(); } catch (error) { say("Nie udało się uruchomić podglądu: " + error.message); stopCamera(); return; }
        still.hidden = true;
        video.hidden = false;
        beginSession(video, "Szukam planszy… Ustaw kartkę w kadrze.");
        $("stop").disabled = false;
    }

    function cameraErrorText(error) {
        switch (error && error.name) {
            case "NotAllowedError":
            case "SecurityError":
                return "Brak zgody na kamerę. Zezwól na dostęp w ustawieniach przeglądarki dla tej strony i spróbuj ponownie. Możesz też wczytać zdjęcie.";
            case "NotFoundError":
            case "OverconstrainedError":
                return "Nie znaleziono kamery. Możesz wczytać zdjęcie sudoku.";
            case "NotReadableError":
                return "Kamera jest zajęta przez inną aplikację. Zamknij ją i spróbuj ponownie.";
            default:
                return "Nie udało się włączyć kamery (" + ((error && error.name) || "błąd") + "). Możesz wczytać zdjęcie.";
        }
    }

    function stopCamera() {
        if (stream) stream.getTracks().forEach((t) => t.stop());
        stream = null;
        video.srcObject = null;
        endSession();
        $("stop").disabled = true;
        say("Kamera jest wyłączona.");
    }

    function loadPhoto(file) {
        if (!file) return;
        stopCamera();
        const url = URL.createObjectURL(file);
        still.onload = () => {
            video.hidden = true;
            still.hidden = false;
            beginSession(still, "Szukam planszy na zdjęciu…");
            URL.revokeObjectURL(url);
        };
        still.onerror = () => { say("Nie udało się wczytać tego pliku jako obrazu."); URL.revokeObjectURL(url); };
        still.src = url;
    }

    // ---- processing loop ----------------------------------------------------------------------------------

    function beginSession(element, message) {
        source = element;
        stage.hidden = false;
        stabilizer = Scan.createStabilizer();
        corners = null; current = null; lastRead = 0;
        say(message);
        if (!classify) { say("Przygotowuję rozpoznawanie cyfr…"); classify = buildClassifier(); say(message); }
        if (!running) { running = true; requestAnimationFrame(frame); }
    }

    function endSession() {
        running = false;
        source = null;
        stage.hidden = true;
        ctx.clearRect(0, 0, overlay.width, overlay.height);
    }

    function sourceSize() {
        return source === video ? [video.videoWidth, video.videoHeight] : [still.naturalWidth, still.naturalHeight];
    }

    function frame(now) {
        if (!running) return;
        const [w, h] = sourceSize();
        if (w && h) {
            if (overlay.width !== w || overlay.height !== h) { overlay.width = w; overlay.height = h; }
            if (now - lastDetect >= DETECT_EVERY_MS) { lastDetect = now; detect(now, w, h); }
            draw(w, h);
        }
        requestAnimationFrame(frame);
    }

    function detect(now, w, h) {
        const scale = WORK_WIDTH / w, ww = WORK_WIDTH, wh = Math.round(h * scale);
        if (work.width !== ww || work.height !== wh) { work.width = ww; work.height = wh; }
        workCtx.drawImage(source, 0, 0, ww, wh);
        const gray = Scan.toGray(workCtx.getImageData(0, 0, ww, wh).data, ww, wh);
        const found = Scan.findGrid(gray, ww, wh);
        if (!found) {
            if (corners && now - lastSeen > LOST_AFTER_MS) { corners = null; if (!current) say("Szukam planszy… Ustaw kartkę w kadrze."); }
            return;
        }
        corners = Scan.smoothCorners(corners, found);
        lastSeen = now;
        // a locked puzzle is only re-checked now and then; searching reads every time until it locks
        if (current && now - lastRead < READ_EVERY_MS) return;
        lastRead = now;
        const text = Scan.readDigits(Scan.warp(gray, ww, wh, found), classify);
        const before = stabilizer.locked;
        const locked = stabilizer.feed(text).locked;
        if (locked && locked !== before) onLocked(locked);
        else if (!locked && before) { current = null; say("Plansza się zmieniła, szukam od nowa…"); }
        else if (!locked && !current) say("Czytam cyfry… (trzymaj kartkę nieruchomo)");
    }

    // ---- solving (once per puzzle) ------------------------------------------------------------------------

    async function onLocked(puzzle) {
        if (solved.has(puzzle)) { useSolution(puzzle, solved.get(puzzle)); return; }
        if (pending === puzzle) return;
        pending = puzzle;
        say("Plansza odczytana, rozwiązuję…");
        try {
            const response = await fetch("/api/solver", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ puzzle }),
            });
            if (response.ok) {
                const body = await response.json();
                solved.set(puzzle, body.solution);
                useSolution(puzzle, body.solution, body.unique);
            } else {
                solved.set(puzzle, null); // do not ask again for this exact reading
                useSolution(puzzle, null);
            }
        } catch (error) {
            say("Nie mogę połączyć się z serwerem, żeby rozwiązać planszę. Spróbuję przy kolejnym odczycie.");
            stabilizer.reset();
        } finally {
            pending = null;
        }
    }

    function useSolution(puzzle, solution, unique = true) {
        if (stabilizer.locked !== puzzle) return; // the camera has moved on in the meantime
        if (solution) {
            current = { puzzle, solution };
            const givens = [...puzzle].filter((c) => c !== "0").length;
            say(`Rozwiązano (${givens} cyfr podanych)` + (unique ? "." : ". Uwaga: ta łamigłówka ma więcej niż jedno rozwiązanie, pokazuję jedno z nich."));
        } else {
            current = null;
            say("Odczytana plansza nie ma rozwiązania, pewnie któraś cyfra została źle odczytana. Popraw ustawienie kartki lub światło.");
        }
    }

    // ---- overlay ------------------------------------------------------------------------------------------

    function draw(w, h) {
        ctx.clearRect(0, 0, w, h);
        if (!corners) return;
        const k = w / WORK_WIDTH;
        const quad = corners.map(([x, y]) => [x * k, y * k]);
        ctx.lineWidth = Math.max(2, w / 300);
        ctx.strokeStyle = current ? "rgba(46, 160, 67, 0.9)" : "rgba(255, 193, 7, 0.9)";
        ctx.beginPath();
        quad.forEach(([x, y], i) => (i ? ctx.lineTo(x, y) : ctx.moveTo(x, y)));
        ctx.closePath();
        ctx.stroke();
        if (!current || !showSolution) return;
        ctx.textAlign = "center";
        ctx.textBaseline = "middle";
        ctx.font = "bold 70px sans-serif";
        ctx.fillStyle = "#1f9d3a";
        ctx.strokeStyle = "rgba(255, 255, 255, 0.95)";
        ctx.lineWidth = 8;
        ctx.lineJoin = "round";
        for (let i = 0; i < 81; i++) {
            if (current.puzzle[i] !== "0") continue;
            const [a, b, c, d, e, f] = Scan.cellTransform(quad, Math.floor(i / 9), i % 9);
            ctx.setTransform(a / 100, b / 100, c / 100, d / 100, e, f); // draw in a 100 x 100 cell
            ctx.strokeText(current.solution[i], 50, 54);
            ctx.fillText(current.solution[i], 50, 54);
        }
        ctx.setTransform(1, 0, 0, 1, 0, 0);
    }

    // ---- wiring -------------------------------------------------------------------------------------------

    $("start").addEventListener("click", startCamera);
    $("stop").addEventListener("click", stopCamera);
    $("photo").addEventListener("change", (event) => { loadPhoto(event.target.files[0]); event.target.value = ""; });
    $("toggle-solution").addEventListener("click", (event) => {
        showSolution = !showSolution;
        event.currentTarget.setAttribute("aria-pressed", String(showSolution));
        event.currentTarget.textContent = "Rozwiązanie: " + (showSolution ? "włączone" : "wyłączone");
    });
    document.addEventListener("visibilitychange", () => { if (document.hidden && stream) stopCamera(); });
    window.addEventListener("pagehide", () => { if (stream) stopCamera(); });
})();
