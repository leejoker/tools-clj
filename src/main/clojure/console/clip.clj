(ns console.clip
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [babashka.process :as p]
   [clojure.string :as s])
  (:import (jna TclLib)))

(defn detect-copy-cmd
  "Detect the OS clipboard copy command vector."
  [os-name which-fn env-fn]
  (let [os-lower (s/lower-case (or os-name ""))]
    (cond
      (s/includes? os-lower "mac")
      ["pbcopy"]

      (s/includes? os-lower "win")
      ["cmd" "/c" "clip"]

      (s/includes? os-lower "linux")
      (cond
        (and (not (s/blank? (env-fn "WAYLAND_DISPLAY"))) (which-fn "wl-copy"))
        ["wl-copy"]

        (which-fn "xclip")
        ["xclip" "-selection" "clipboard"]

        (which-fn "xsel")
        ["xsel" "--clipboard" "--input"]

        (which-fn "wl-copy")
        ["wl-copy"]

        :else nil)

      :else nil)))

(defn detect-paste-cmd
  "Detect the OS clipboard paste command vector."
  [os-name which-fn env-fn]
  (let [os-lower (s/lower-case (or os-name ""))]
    (cond
      (s/includes? os-lower "mac")
      ["pbpaste"]

      (s/includes? os-lower "win")
      ["powershell" "-NoProfile" "-Command" "Get-Clipboard"]

      (s/includes? os-lower "linux")
      (cond
        (and (not (s/blank? (env-fn "WAYLAND_DISPLAY"))) (which-fn "wl-paste"))
        ["wl-paste" "--no-newline"]

        (which-fn "xclip")
        ["xclip" "-selection" "clipboard" "-o"]

        (which-fn "xsel")
        ["xsel" "--clipboard" "--output"]

        (which-fn "wl-paste")
        ["wl-paste" "--no-newline"]

        :else nil)

      :else nil)))

(defn copy-text!
  "Copy `text` to the system clipboard, optionally using native popup via `TclLib`."
  [text {:keys [notify]}]
  (let [native-ok? (when notify
                     (try
                       (zero? (.SetClipboardUTF8 TclLib/INSTANCE text))
                       (catch Throwable _
                         false)))]
    (when-not native-ok?
      (let [cmd (detect-copy-cmd (System/getProperty "os.name") fs/which #(System/getenv %))]
        (when-not cmd
          (throw (ex-info "No clipboard copy tool found. Install wl-clipboard (wl-copy), xclip, or xsel on Linux."
                          {})))
        (p/check (p/process cmd {:in text :out :inherit :err :inherit}))))))

(defn paste-text!
  "Read text from the system clipboard."
  []
  (let [cmd (detect-paste-cmd (System/getProperty "os.name") fs/which #(System/getenv %))]
    (when-not cmd
      (throw (ex-info "No clipboard paste tool found. Install wl-clipboard (wl-paste), xclip, or xsel on Linux."
                      {})))
    (:out (p/check (p/process cmd {:out :string :err :inherit})))))

(defn run-clip
  "Handle `tcl clip <copy|paste> [text]`."
  [{:keys [opts args]}]
  (let [[action & text-args] args]
    (case action
      ("copy" "c")
      (let [text (if (seq text-args)
                   (s/join " " text-args)
                   (slurp *in*))]
        (copy-text! text opts))

      ("paste" "p")
      (do
        (print (paste-text!))
        (flush))

      (throw (ex-info "Usage: tcl clip <copy|paste> [text]" {:action action})))))
