// Reads `adb shell dumpsys gfxinfo <package> framestats` text on stdin and prints frame and input-to-draw percentiles as "name value unit" lines.
// Column names are read from the header, because they differ between Android versions. Pure text in, text out: no device needed to test it.
'use strict';
let text = '';
process.stdin.on('data', d => (text += d)).on('end', () => {
  const lines = text.split(/\r?\n/);
  const start = lines.findIndex(l => l.startsWith('---PROFILEDATA---'));
  if (start < 0) { console.log('framestats: no ---PROFILEDATA--- block (is the package drawing?)'); process.exit(0); }
  const header = lines[start + 1].split(',').map(s => s.trim());
  const col = n => header.indexOf(n);
  const rows = [];
  for (let i = start + 2; i < lines.length && !lines[i].startsWith('---PROFILEDATA---'); i++) {
    const f = lines[i].split(',').map(Number);
    if (f.length >= header.length - 1 && f[col('Flags')] === 0) rows.push(f); // flags 0 = a normal frame
  }
  const ms = ns => ns / 1e6;
  const pct = (a, p) => { if (!a.length) return NaN; const s = [...a].sort((x, y) => x - y); return s[Math.min(s.length - 1, Math.ceil(p / 100 * s.length) - 1)]; };
  const out = (name, a, unit) => console.log(`${name} p50 ${pct(a, 50).toFixed(1)} p95 ${pct(a, 95).toFixed(1)} max ${a.length ? Math.max(...a).toFixed(1) : 'NaN'} ${unit} (n=${a.length})`);
  const iV = col('IntendedVsync'), done = col('FrameCompleted');
  if (iV < 0 || done < 0) { console.log('framestats: IntendedVsync/FrameCompleted columns missing'); process.exit(0); }
  const frame = rows.map(r => ms(r[done] - r[iV])).filter(x => x >= 0);
  out('frame_time', frame, 'ms');
  console.log(`frames_over_16ms ${frame.filter(x => x > 16.7).length} of ${frame.length} (${frame.length ? (100 * frame.filter(x => x > 16.7).length / frame.length).toFixed(1) : 'NaN'} %)`);
  console.log(`frames_over_32ms ${frame.filter(x => x > 32).length} of ${frame.length}`);
  // input to draw: the first touch of the frame to the frame being done. Android 12+ has GestureStartTime, older has OldestInputEvent.
  const inCol = ['OldestInputEvent', 'GestureStartTime'].map(col).find(c => c >= 0);
  if (inCol === undefined) { console.log('input_to_draw: not available on this Android version (use a Perfetto trace)'); process.exit(0); }
  const touch = rows.filter(r => r[inCol] > 0 && r[inCol] < 1e18 && r[done] > r[inCol]).map(r => ms(r[done] - r[inCol]));
  out('input_to_draw', touch, 'ms');
});
