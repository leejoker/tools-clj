(ns console.ocr
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [babashka.process :refer [shell]]
   [clojure.string :as s]
   [util.image-util :refer [png-valid?]]
   [util.ollama :as ollama]
   [util.os :refer [base64-encode cmd cmd-run load-config temp-dir]])
  (:import (jna TclLib)))

(defrecord OcrConfig [snip-exec-path tesseract-path tmp-image-path base-url model-name model-type timeout-sec])

(defn load-ocr-config
  "Load OCR settings from `.tclrc` with defaults."
  []
  (OcrConfig. (load-config :snipExecPath "snipaste")
              (load-config :tesseractPath "tesseract")
              (load-config :tmpImagePath (temp-dir))
              (load-config :baseUrl "http://127.0.0.1:11434")
              (load-config :modelName "qwen2.5vl:3b")
              (load-config :modelType "ollama")
              (load-config :ocrTimeoutSec 60)))

(defn detect-screenshot-cmd
  "Detect an available screenshot command vector across Snipaste, macOS, and Linux."
  [snip-exec-path image-path os-name which-fn]
  (let [os-lower (s/lower-case (or os-name ""))]
    (cond
      (and (not (s/blank? snip-exec-path))
           (or (fs/exists? snip-exec-path) (which-fn snip-exec-path)))
      [snip-exec-path "snip" "-o" image-path]

      (s/includes? os-lower "mac")
      ["screencapture" "-i" image-path]

      (s/includes? os-lower "linux")
      (cond
        (which-fn "flameshot") ["flameshot" "gui" "--path" image-path]
        (which-fn "scrot")     ["scrot" "-s" image-path]
        (which-fn "import")    ["import" image-path]
        :else                  nil)

      :else nil)))

(defn local-ocr
  [tesseract-path image-path]
  (let [result-lines (cmd (str tesseract-path " " image-path " stdout -l eng+chi_sim"))
        result-str (s/join System/lineSeparator result-lines)]
    result-str))

(defn llm-ocr
  "Run OCR via Ollama or OpenAI-compatible vision endpoint."
  [image-path base-url model-name model-type]
  (let [prompt "帮我识别图片中的内容，并输出原始内容，不要包含其他的文字，也不要输出markdown格式的数据"
        images [(base64-encode image-path)]]
    (if (= (s/lower-case (str model-type)) "ollama")
      (ollama/generate base-url model-name prompt images)
      (ollama/openai-generate base-url model-name prompt images (ollama/image-mime-type image-path)))))

(defn handle-ocr-content
  [content]
  (-> (or content "")
      (s/replace-first #"```(\w+)\n" "")
      (s/replace #"```" "")
      s/trim-newline))

(defn copy-to-clipboard
  [content]
  (.SetClipboardUTF8 TclLib/INSTANCE content))

(defn- wait-for-png
  [image-path timeout-sec]
  (let [deadline (+ (System/currentTimeMillis) (* (max 1 (long timeout-sec)) 1000))]
    (loop []
      (cond
        (and (fs/exists? image-path) (png-valid? image-path))
        true

        (>= (System/currentTimeMillis) deadline)
        false

        :else
        (do
          (Thread/sleep 200)
          (recur))))))

(defn- capture-screenshot!
  [config]
  (let [image-path (str (fs/absolutize (fs/path (:tmp-image-path config) "ocr.png")))
        os-name    (System/getProperty "os.name")
        cmd-vec    (detect-screenshot-cmd (:snip-exec-path config) image-path os-name fs/which)]
    (when-not cmd-vec
      (throw (ex-info "No screenshot tool available. Pass an image file path directly (e.g. `tcl ocr ./image.png`) or install Snipaste/flameshot/scrot."
                      {:os os-name})))
    (when (fs/exists? image-path)
      (fs/delete image-path))
    (if (= (first cmd-vec) (:snip-exec-path config))
      (cmd-run (s/join " " cmd-vec))
      (apply shell cmd-vec))
    (when-not (wait-for-png image-path (:timeout-sec config))
      (throw (ex-info "Screenshot capture timed out or was cancelled."
                      {:image-path image-path})))
    image-path))

(defn- output-ocr-result
  [cleaned stdout?]
  (if stdout?
    (println cleaned)
    (try
      (copy-to-clipboard cleaned)
      (catch Throwable t
        (binding [*out* *err*]
          (println "Warning: failed to copy to clipboard (" (.getMessage t) "), printing to stdout:"))
        (println cleaned)))))

(defn run-ocr
  [{:keys [opts args]}]
  (let [config     (load-ocr-config)
        base-url   (or (:base-url opts) (:base-url config))
        model-name (or (:model opts) (:model-name config))
        opt-type   (some-> (:type opts) s/lower-case)
        model-type (case opt-type
                     "local"    "local"
                     "ollama"   "ollama"
                     "openai"   "openai"
                     "deepseek" "openai"
                     (:model-type config))
        image-path (if-let [arg-path (first args)]
                     (let [abs (str (fs/absolutize arg-path))]
                       (when-not (fs/exists? abs)
                         (throw (ex-info (str "Image file not found: " arg-path) {:path abs})))
                       abs)
                     (capture-screenshot! config))
        raw-text   (if (= model-type "local")
                     (local-ocr (:tesseract-path config) image-path)
                     (llm-ocr image-path base-url model-name model-type))
        cleaned    (handle-ocr-content raw-text)]
    (output-ocr-result cleaned (:stdout opts))))
