(ns config.config-cmd
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [cheshire.core :as json]
   [clojure.string :as s]
   [util.os :refer [config-file config-json env-path save-config-file]]))

(def default-config-map
  {:debug            false
   :filenameMaxWidth 70
   :gitProxy         ""
   :modelType        "ollama"
   :baseUrl          "http://127.0.0.1:11434"
   :modelName        "qwen2.5vl:3b"
   :apiKey           ""
   :tesseractPath    "tesseract"
   :snipExecPath     "snipaste"
   :upgradeRepo      "leejoker/tools-clj"})

(defn parse-config-value
  "Parse string value into boolean, integer, or string."
  [v]
  (cond
    (= "true" v)                true
    (= "false" v)               false
    (re-matches #"-?\d+" (str v)) (Long/parseLong (str v))
    :else                       (str v)))

(defn run-config
  "Handle `tcl config` subcommands: no args, `path`, `init`, `get <key>`, `set <key> <value>`."
  [{:keys [opts args]}]
  (let [[sub k v] args]
    (case sub
      nil
      (let [abs-path (str (fs/absolutize (env-path)))]
        (println (json/generate-string {:TOOLS_CLJ_HOME abs-path
                                        :config         (config-json)}
                                       {:pretty true})))

      "path"
      (println (str (fs/absolutize (config-file))))

      "init"
      (let [cf (config-file)]
        (if (and (fs/exists? cf) (not (:force opts)))
          (println "Config file already exists at" (str (fs/absolutize cf)) "(use --force to overwrite)")
          (do
            (save-config-file default-config-map)
            (println "Initialized config at" (str (fs/absolutize cf))))))

      "get"
      (do
        (when (s/blank? k)
          (throw (ex-info "Config key is required. Usage: tcl config get <key>" {})))
        (let [cfg (config-json)
              kw  (keyword k)]
          (if (and (map? cfg) (contains? cfg kw))
            (println (get cfg kw))
            (throw (ex-info (str "Config key not found: " k) {:key k})))))

      "set"
      (do
        (when (or (s/blank? k) (nil? v))
          (throw (ex-info "Key and value are required. Usage: tcl config set <key> <value>" {})))
        (let [cfg     (or (config-json) {})
              parsed  (parse-config-value v)
              updated (assoc cfg (keyword k) parsed)]
          (save-config-file updated)
          (println "Set" k "=" (pr-str parsed))))

      (throw (ex-info (str "Unknown config subcommand: " sub
                           ". Supported: path, init, get <key>, set <key> <value>")
                      {:subcommand sub})))))
