// Shared by the journey, practice meadow and arenas. All voices are synthesized locally.
window.ValeAudio = (() => {
  "use strict";
  const key = "habit-quest:sound:v1";
  const defaults = { muted: false, effects: 85, ambience: 65, music: 55 };
  const channels = ["effects", "ambience", "music"];
  const listeners = new Set();
  const voices = new Map();
  let settings = { ...defaults };
  try {
    const saved = JSON.parse(localStorage.getItem(key));
    if (saved && typeof saved.muted === "boolean") settings.muted = saved.muted;
    for (const channel of channels) {
      if (Number.isFinite(saved?.[channel])) settings[channel] = Math.max(0, Math.min(100, saved[channel]));
    }
  } catch (_) {}
  let context, master, grain, buses, scene, clock, nextBeat, beat = 0;
  const hz = midi => 440 * 2 ** ((midi - 69) / 12);

  function applyMix() {
    if (!context) return;
    const now = context.currentTime;
    master.gain.setTargetAtTime(settings.muted || document.hidden ? 0 : .72, now, .012);
    for (const channel of channels) buses[channel].gain.setTargetAtTime(settings[channel] / 100, now, .018);
  }

  function unlock() {
    if (settings.muted || document.hidden) return;
    try {
      if (!context) {
        const Audio = window.AudioContext || window.webkitAudioContext;
        if (!Audio) return;
        context = new Audio();
        master = context.createGain();
        // Round off bright transients before they reach a small phone speaker.
        const warmth = context.createBiquadFilter();
        warmth.type = "lowpass";
        warmth.frequency.value = 2900;
        warmth.Q.value = .58;
        const limiter = context.createDynamicsCompressor();
        limiter.threshold.value = -16;
        limiter.ratio.value = 3;
        master.connect(warmth);
        warmth.connect(limiter);
        limiter.connect(context.destination);
        buses = {};
        for (const channel of channels) {
          buses[channel] = context.createGain();
          buses[channel].gain.value = settings[channel] / 100;
          buses[channel].connect(master);
        }
        // Reuse one noise bed. Each stroke reads a different slice of it.
        grain = context.createBuffer(1, context.sampleRate * 2, context.sampleRate);
        const samples = grain.getChannelData(0);
        for (let i = 0; i < samples.length; i++) samples[i] = Math.random() * 2 - 1;
        context.onstatechange = syncClock;
        applyMix();
      }
      if (context.state === "suspended" || context.state === "interrupted") {
        context.resume().then(syncClock).catch(() => {});
      } else syncClock();
    } catch (_) { /* Audio is optional when the device has no audio output. */ }
  }

  function voice(channel, wave, startHz, endHz, duration, level, delay = 0, attack = .018) {
    if (!context || context.state !== "running" || settings.muted || document.hidden || !settings[channel] || voices.size >= 64) return;
    const at = context.currentTime + Math.max(0, delay), end = at + duration;
    const gain = context.createGain(), isNoise = wave === "noise";
    const source = isNoise ? context.createBufferSource() : context.createOscillator();
    let filter;
    if (isNoise) {
      source.buffer = grain;
      filter = context.createBiquadFilter();
      filter.type = "bandpass";
      filter.Q.value = .76;
      source.connect(filter);
      filter.connect(gain);
    } else {
      source.type = wave;
      source.connect(gain);
    }
    const pitch = isNoise ? filter.frequency : source.frequency;
    pitch.setValueAtTime(startHz, at);
    pitch.exponentialRampToValueAtTime(endHz, end);
    gain.gain.setValueAtTime(.00001, at);
    gain.gain.exponentialRampToValueAtTime(level, at + Math.min(attack, duration / 3));
    if (channel === "ambience" && duration > 1) {
      gain.gain.exponentialRampToValueAtTime(level * .65, end - .35);
    }
    gain.gain.exponentialRampToValueAtTime(.00001, end);
    gain.connect(buses[channel]);
    voices.set(source, { channel, gain });
    source.onended = () => {
      source.disconnect();
      filter?.disconnect();
      gain.disconnect();
      voices.delete(source);
    };
    if (isNoise) source.start(at, Math.random() * Math.max(0, 2 - duration));
    else source.start(at);
    source.stop(end);
  }
  const tone = (a, b, t, wave = "triangle", level = .10, delay = 0) => voice("effects", wave, a, b, t, level, delay);
  const noise = (t, level, freq, delay = 0, end = freq) => voice("effects", "noise", freq, end, t, level, delay);
  const phrase = (notes, spacing = .10, wave = "sine") => notes.forEach((n, i) => tone(hz(n), hz(n), .32, wave, .16, i * spacing));

  // A 32-pulse phrase per setting. Meter, bass and instrumentation change with the room.
  const scores = {
    meadow: { pulse:.43, bass:[50,55,59,57], notes:[69,0,73,0,74,0,0,0,71,0,69,0,66,0,0,0,69,0,66,0,62,0,64,0,66,0,69,0,64,0,0,0] },
    room:   { pulse:.51, bass:[50,54,55,57], notes:[66,0,0,69,0,0,0,0,64,0,66,0,0,0,0,0,62,0,67,0,0,0,0,0,64,0,0,61,0,0,0,0] },
    wild:   { pulse:.29, bass:[50,50,53,55], notes:[62,0,69,0,65,67,69,0,72,0,69,67,65,0,0,0,65,0,72,0,68,70,72,0,67,0,70,69,67,0,0,0] },
    spar:   { pulse:.32, bass:[48,53,55,48], notes:[67,0,0,64,67,0,69,0,72,0,69,0,65,0,0,0,71,0,0,67,65,0,62,0,64,0,67,0,60,0,0,0] },
    tower:  { pulse:.48, bass:[45,41,48,43], notes:[76,0,0,0,71,0,72,0,0,0,69,0,65,0,0,0,72,0,0,0,79,0,76,0,74,0,0,71,0,0,0,0] },
  };

  function playBeat(delay) {
    const { score, place, weather } = scene, tune = scores[score];
    const i = beat % 32, bass = tune.bass[Math.floor(i / 8)], note = tune.notes[i];
    const music = (wave, n, duration, level, offset = 0) => voice("music", wave, hz(n), hz(n), duration, level, delay + offset, .015);
    if (note) {
      music(score === "tower" ? "sine" : "triangle", note, score === "tower" ? .98 : .50, .13);
      if (score === "tower") music("sine", note + 7, .36, .028);
    }
    if (i % 8 === 0 || (score === "wild" && i % 4 === 2)) music("sine", bass, .72, .17);
    if ((score === "wild" || score === "spar") && i % 4 === 2) {
      voice("music", "noise", 950, 480, .09, .15, delay);
      music("triangle", bass + 12, .12, .09);
    }
    const air = (wave, a, b, t, level, offset = 0, rise = .018) => voice("ambience", wave, a, b, t, level, delay + offset, rise);
    if (place === "meadow") {
      if (i % 4 === 0) air("noise", weather === "rain" ? 2450 : 740, weather === "rain" ? 1550 : 470, Math.min(1.95, tune.pulse * 4 + .12), weather === "rain" ? .18 : .13, 0, .40);
      if (weather === "rain" && i % 3 === 1) air("sine", 1100, 630, .07, .059);
      if (weather !== "rain" && score !== "wild" && i === 10 && beat % 96 !== 42) {
        air("sine", 710, 900, .17, .040);
        air("sine", 860, 690, .21, .035, .18);
      }
    } else if (place === "tower" && i % 2 === 0) {
      air("noise", i % 4 ? 1750 : 1230, 820, .075, .18);
      air("sine", 780, 730, .14, .050, .065);
    } else if (place === "spar" && i % 8 === 6) {
      air("noise", 900, 620, .14, .18);
      air("noise", 780, 540, .16, .085, .10);
    }
    beat++;
  }

  function schedule() {
    // Skip missed beats if the tab or device stalled, never play them in a burst.
    if (nextBeat < context.currentTime) nextBeat = context.currentTime + .015;
    while (nextBeat < context.currentTime + .20) {
      playBeat(nextBeat - context.currentTime);
      nextBeat += scores[scene.score].pulse;
    }
  }
  function syncClock() {
    const playing = scene && context?.state === "running" && !settings.muted && !document.hidden && (settings.ambience || settings.music);
    if (!playing || clock) {
      if (!playing) { clearInterval(clock); clock = null; }
      return;
    }
    nextBeat = context.currentTime + .025;
    schedule();
    clock = setInterval(schedule, 100);
  }
  function stopVoices(all) {
    if (!context) return;
    const now = context.currentTime;
    for (const [source, { channel, gain }] of voices) {
      if (!all && channel === "effects") continue;
      gain.gain.cancelScheduledValues(now);
      gain.gain.setTargetAtTime(.00001, now, .012);
      source.stop(now + .05);
    }
  }
  function enter(place, score = place, weather = "sun") {
    const current = { place, score, weather };
    scene = current;
    beat = 0;
    clearInterval(clock); clock = null;
    stopVoices(false);
    if (navigator.userActivation?.isActive) unlock();
    syncClock();
    return () => {
      if (scene !== current) return;
      scene = null;
      syncClock();
      stopVoices(false);
    };
  }
  function change(name, value) {
    settings = { ...settings, [name]: value };
    try { localStorage.setItem(key, JSON.stringify(settings)); } catch (_) {}
    applyMix();
    if (settings.muted) stopVoices(true);
    else unlock();
    syncClock();
    listeners.forEach(fn => fn());
  }
  const activate = () => { if (scene && context?.state !== "running") unlock(); };
  for (const event of ["pointerdown", "pointerup", "keydown"]) document.addEventListener(event, activate, true);
  function pause() {
    clearInterval(clock); clock = null;
    stopVoices(true);
    context?.suspend().catch(() => {});
  }
  document.addEventListener("visibilitychange", () => {
    applyMix();
    if (document.hidden) pause();
    else if (context && scene) unlock();
  });
  window.addEventListener("pagehide", pause);
  window.addEventListener("pageshow", () => { if (context && scene) unlock(); });

  // Cast, contact and creature calls share a material and pitch range per element.
  const materials = {
    WATER:    {wave:"sine",     pitch:360, end:790, air:1900, taps:3},
    FIRE:     {wave:"triangle", pitch:170, end:75,  air:1100, taps:2},
    GRASS:    {wave:"triangle", pitch:530, end:230, air:3100, taps:3},
    ELECTRIC: {wave:"sine",     pitch:490, end:220, air:2800, taps:4},
    ROCK:     {wave:"triangle", pitch:140, end:48,  air:460,  taps:2},
    ICE:      {wave:"sine",     pitch:980, end:1380,air:4200, taps:3},
    FLYING:   {wave:"sine",     pitch:640, end:380, air:2400, taps:2},
    BUG:      {wave:"triangle", pitch:270, end:510, air:1950, taps:4},
  };
  const material = dim => materials[dim] || materials.ROCK;
  function cast(dim, style, dash, move) {
    const m = material(dim), rate = style === "swift" ? .73 : style === "heavy" ? 1.24 : 1;
    const length = (dash ? .105 : .21) * rate;
    if (move === "Shell Spout") {
      noise(.43 * rate, .39, 760, .035, 3450);
      tone(285, 840, .15, "sine", .16);
      tone(410, 1080, .17, "sine", .14, .12 * rate);
      return;
    }
    if (move === "Tail Blaze") {
      noise(.32 * rate, .39, 410, 0, 2100);
      tone(125, 64, .25, "triangle", .13);
      for (const delay of [.04, .12, .16, .23]) noise(.035, .38, 2700, delay * rate);
      return;
    }
    if (move === "Vine Lash") {
      noise(.17 * rate, .28, 1100, 0, 2250);
      noise(.09, .25, 1450, .13 * rate);
      tone(580, 160, .17, "triangle", .20, .12 * rate);
      return;
    }
    noise(length * 1.5, .22, m.air * .72, 0, m.air * 1.3);
    for (let i = 0; i < m.taps; i++) {
      const bend = 1 + i * .12;
      tone(m.pitch * bend / rate, m.end * bend / rate, length, m.wave, m.wave === "square" ? .066 : .12, i * length * .36);
    }
  }
  function impact(dim, heavy) {
    const m = material(dim);
    tone(heavy ? 126 : 172, 48, heavy ? .23 : .14, "triangle", .28);
    noise(heavy ? .25 : .15, .39, m.air, .005, m.air * .52);
    tone(m.end, m.pitch * .55, .13, m.wave, .080, .018);
  }
  function cry(c, elder) {
    const m = material(c.dim);
    let hash = 0;
    for (const ch of c.id) hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
    const pitch = hz(50 + hash % 9) * (elder ? .75 : 1);
    voice("effects", "sine", pitch * .94, pitch * 1.1, .23, .18, 0, .055);
    voice("effects", "triangle", pitch * 1.06, pitch * .86, elder ? .39 : .28, .095, .14, .045);
    noise(.18, .045, m.air * .36, .02, 420);
  }
  function step(surface, running) {
    const pitch = .9 + Math.random() * .2, vol = running ? .22 : .16;
    if (surface === "grass") {
      noise(.14, vol * 1.35, 2350 * pitch, 0, 1320);
      noise(.07, vol * .65, 3100, .044);
    } else if (surface === "wood") {
      tone(275 * pitch, 120, .10, "triangle", vol);
      noise(.07, vol, 1100);
    } else if (surface === "stone") {
      noise(.08, vol * 1.45, 1820, 0, 720);
      tone(610 * pitch, 330, .13, "sine", vol * .7, .013);
    } else noise(.10, vol * 1.3, 980 * pitch, 0, 570);
    tone(115 * pitch, 56, .095, "sine", vol * .86);
  }
  return {
    unlock, enter, step, cast, impact, cry, change,
    read: () => settings,
    subscribe: fn => { listeners.add(fn); return () => listeners.delete(fn); },
    swing: () => noise(.12, .23, 1450, 0, 3400),
    hit: big => impact("ROCK", big),
    heavy: () => impact("ROCK", true),
    block: () => { tone(570, 410, .14, "triangle", .19); tone(905, 880, .20, "sine", .13, .018); },
    dodge: () => noise(.20, .26, 2800, 0, 780),
    charge: () => tone(140, 550, .39, "triangle", .09),
    special: () => cast("ELECTRIC", "normal", false),
    warn: () => { tone(740, 680, .085, "triangle", .23); tone(880, 790, .12, "triangle", .21, .14); },
    perfect: () => phrase([79, 86]),
    heal: () => phrase([69, 73, 76, 81], .085),
    stagger: () => tone(420, 120, .28, "triangle", .16),
    roar: () => { tone(145, 83, .43, "triangle", .11); noise(.40, .22, 410); },
    ko: () => { tone(225, 64, .46, "triangle", .15); noise(.23, .19, 570); },
    win: tower => phrase(tower ? [69, 76, 81, 83, 88] : [62, 66, 69, 74], .13, tower ? "sine" : "triangle"),
    shake: count => { tone(580 + count * 55, 335, .085, "triangle", .18); noise(.065, .21, 1250, .034); },
    caught: () => phrase([74, 78, 81, 86], .095),
    pickup: () => phrase([78, 85], .075),
    signal: tower => { if (tower) phrase([76, 71], .115); else { noise(.10, .28, 1200); noise(.11, .22, 900, .11); } },
    encounter: () => phrase([62, 69, 72], .078, "triangle"),
  };
})();
