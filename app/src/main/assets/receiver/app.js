'use strict';
const statusText = document.querySelector('#status'), movie = document.querySelector('video');
const join = document.querySelector('#join'), leave = document.querySelector('#leave');
let code = location.hash.slice(1), closed = false, loaded = false, ready = false, returning = false;
history.replaceState(null, '', '/receiver');
function end(reason) {
    closed = true;
    movie.pause();
    movie.removeAttribute('src');
    movie.load();
    movie.hidden = join.hidden = leave.hidden = true;
    statusText.textContent = reason;
}
async function send(path, headers) {
    const abort = new AbortController();
    const timer = setTimeout(() => abort.abort(), 5000);
    try {
        const r = await fetch(path, {method:'POST', mode:'same-origin', redirect:'error',
            cache:'no-store', signal:abort.signal, headers:Object.assign({'X-CineVault':'1'}, headers)});
        if (!r.ok) throw Error();
        return r.status === 202 ? '' : await r.text();
    } finally { clearTimeout(timer); }
}
async function poll() {
    if (closed) return;
    try {
        const state = returning ? 'returned' : movie.error ? 'unsupported' :
            movie.ended ? 'ended' : movie.paused ? 'paused' : movie.readyState < 3 ? 'waiting' : 'playing';
        const details = await send('/status', ready || returning || movie.error ? {
            'X-State':state, 'X-Position':String(Math.round(movie.currentTime * 1000) || 0)
        } : {});
        if (closed) return;
        if (state === 'returned') return end('Returned to sender.');
        if (state === 'unsupported') return end('Playback failed. Check browser codec support and connection.');
        if (details && !loaded) {
            loaded = true;
            const [mime, start] = details.split(' ');
            if (!movie.canPlayType(mime)) {
                await send('/status', {'X-State':'unsupported','X-Position':'0'});
                return end('This browser does not report support for this container.');
            }
            statusText.textContent = 'Press Play. Audio and subtitle options depend on this browser.';
            movie.hidden = leave.hidden = false;
            movie.onloadedmetadata = () => { movie.currentTime = Number(start)/1000; ready = true; };
            movie.src = '/movie';
            movie.focus();
        }
        setTimeout(poll, returning ? 0 : 1000);
    } catch (_) { end('Session unavailable. Return to Quick Connect and request a new invitation.'); }
}
join.onclick = async () => {
    join.disabled = true;
    try {
        const id = await send('/join', {'X-Invite':code});
        code = '';
        join.hidden = true;
        statusText.textContent = 'Compare this code on the sender and approve there · ' + id;
        poll();
    } catch (_) { end('Invitation unavailable or expired.'); }
};
leave.onclick = () => { movie.pause(); returning = true; leave.disabled = true; };
window.addEventListener('pagehide', () => end('Session closed.'));
if (!window.isSecureContext || !window.fetch || !window.AbortController || !movie.canPlayType || !/^[a-f0-9]{64}$/.test(code))
    end('Open a fresh QR invitation in a supported secure browser.');
