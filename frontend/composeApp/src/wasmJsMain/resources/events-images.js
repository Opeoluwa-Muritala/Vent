(() => {
  const jobs = new Map();
  function stop(id) {
    const job = jobs.get(id);
    if (job) {
      job.input.remove();
      if (job.url) URL.revokeObjectURL(job.url);
    }
    jobs.delete(id);
  }
  function start(id) {
    stop(id);
    const input = document.createElement("input");
    input.type = "file";
    input.accept = "image/jpeg,image/png";
    input.style.display = "none";
    const job = {input, result: "", url: null};
    jobs.set(id, job);
    function finish(value) {
      if (jobs.get(id) !== job) return;
      job.result = value;
      input.remove();
      if (job.url) URL.revokeObjectURL(job.url);
      job.url = null;
    }
    input.oncancel = () => stop(id);
    input.onchange = () => {
      const file = input.files && input.files[0];
      if (!file) return stop(id);
      if (file.size > 8000000 || !["image/jpeg", "image/png"].includes(file.type)) return finish("__error__");
      const image = new Image();
      job.url = URL.createObjectURL(file);
      image.onerror = () => finish("__error__");
      image.onload = () => {
        try {
          if (image.width * image.height > 16000000) return finish("__error__");
          const ratio = Math.min(1, 960 / Math.max(image.width, image.height));
          const canvas = document.createElement("canvas");
          canvas.width = Math.max(1, Math.round(image.width * ratio));
          canvas.height = Math.max(1, Math.round(image.height * ratio));
          const context = canvas.getContext("2d");
          context.fillStyle = "white";
          context.fillRect(0, 0, canvas.width, canvas.height);
          context.drawImage(image, 0, 0, canvas.width, canvas.height);
          for (const quality of [0.85, 0.65, 0.45]) {
            const encoded = canvas.toDataURL("image/jpeg", quality).split(",")[1];
            if (encoded && encoded.length <= 180000) return finish(encoded);
          }
          finish("__error__");
        } catch (_) { finish("__error__"); }
      };
      image.src = job.url;
    };
    document.body.appendChild(input);
    input.click();
  }
  window.eventsImagePicker = {
    start, stop,
    read(id) {
      const job = jobs.get(id);
      if (!job || !job.result) return "";
      const result = job.result;
      stop(id);
      return result;
    }
  };
})();
