// Accès au moteur Android ; dans un navigateur, un faux moteur sert de démonstration.
const cap = window.Capacitor;
export const isApp = !!cap?.isNativePlatform?.();

function demoEngine() {
  const on = {};
  const emit = (name, data) => on[name]?.(data);
  const M = 1e6;
  const samples = [
    { name: 'Anniversaire Léa.mp4', size: 1240 * M, duration: 221, width: 3840, height: 2160, fps: 30, codec: 'video/hevc', hue: 265 },
    { name: 'Plage au coucher du soleil.mp4', size: 412 * M, duration: 194, width: 1920, height: 1080, fps: 30, codec: 'video/avc', hue: 20 },
    { name: 'Spectacle école.mp4', size: 903 * M, duration: 425, width: 1080, height: 1920, fps: 30, codec: 'video/avc', hue: 330 },
    { name: 'Vidéo reçue par message.mp4', size: 19 * M, duration: 104, width: 1280, height: 720, fps: 30, codec: 'video/avc', hue: 190 },
    { name: 'Randonnée_allegee.mp4', size: 96 * M, duration: 187, width: 1920, height: 1080, fps: 30, codec: 'video/hevc', hue: 140, already: true },
  ];
  const thumb = h => 'data:image/svg+xml,' + encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96"><rect width="96" height="96" fill="hsl(${h} 70% 72%)"/><circle cx="66" cy="32" r="13" fill="#fff" opacity=".85"/><path d="M0 96V70l28-24 22 20 16-12 30 26v16z" fill="hsl(${h} 55% 42%)"/></svg>`);
  let jobs = [], timer = 0;
  const stop = () => { clearInterval(timer); timer = 0; };
  return {
    addListener: (name, fn) => { on[name] = fn; },
    info: async () => ({ hevc: true }),
    state: async () => ({ running: !!timer, jobs }),
    async pick() {
      const list = samples;
      list.forEach((s, i) => emit('video', { ...s, id: 'demo' + i, uri: 'demo:' + i, audioBps: 128000, thumb: thumb(s.hue) }));
      return { count: list.length, failed: 0 };
    },
    async start({ jobs: list }) {
      jobs = list.map(j => ({ ...j, status: 'waiting', progress: 0 }));
      timer = setInterval(() => {
        const j = jobs.find(x => x.status === 'waiting' || x.status === 'running');
        if (!j) { stop(); emit('finished', {}); return; }
        j.status = 'running';
        j.progress = Math.min(100, j.progress + 4);
        if (j.progress === 100) { j.status = 'done'; j.outSize = Math.round(j.target * 0.98); }
        emit('job', { ...j });
      }, 90);
    },
    async cancel() {
      stop();
      jobs.forEach(j => { if (j.status === 'waiting' || j.status === 'running') { j.status = 'cancelled'; emit('job', { ...j }); } });
      emit('finished', {});
    },
    clear: async () => { jobs = []; },
    open: async () => { throw new Error('La lecture est disponible dans l’application Android.'); },
  };
}

export const engine = isApp ? cap.Plugins.VideoCompressor : demoEngine();
