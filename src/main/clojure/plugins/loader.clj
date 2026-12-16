(ns plugins.loader
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [babashka.process :as p]
   [clojure.string :as s]
   [config.config :refer [tools-home]]
   [util.draw-table :as dt]
   [util.os :refer [executable?]])
  (:import (java.io File)))

(defn parse-plugin-name
  "Parse an executable filename into `{:name <cmd> :type <kw>}`, or nil if not a `tcl-<name>` plugin."
  [filename windows?]
  (let [fname (str (or filename ""))
        lower (s/lower-case fname)]
    (when (and (not (s/starts-with? fname "."))
               (if windows?
                 (s/starts-with? lower "tcl-")
                 (s/starts-with? fname "tcl-")))
      (let [rest-name (subs fname 4)
            rest-low  (s/lower-case rest-name)]
        (cond
          (or (s/blank? rest-name) (s/includes? rest-name " "))
          nil

          (s/ends-with? rest-low ".bb")
          (let [stem (subs rest-name 0 (- (count rest-name) 3))]
            (when-not (s/blank? stem)
              {:name stem :type :babashka}))

          windows?
          (cond
            (s/ends-with? rest-low ".ps1")
            (let [stem (subs rest-name 0 (- (count rest-name) 4))]
              (when-not (s/blank? stem)
                {:name stem :type :powershell}))

            (some #(s/ends-with? rest-low %) [".exe" ".cmd" ".bat"])
            (let [stem (subs rest-name 0 (- (count rest-name) 4))]
              (when-not (s/blank? stem)
                {:name stem :type :executable}))

            :else nil)

          :else
          {:name rest-name :type :executable})))))

(defn- path-dir-entries
  [plugins-dir]
  (let [path-env  (or (System/getenv "PATH") "")
        path-dirs (remove s/blank? (s/split path-env (re-pattern (java.util.regex.Pattern/quote File/pathSeparator))))]
    (into [{:dir plugins-dir :source :plugins-dir}]
          (map (fn [d] {:dir d :source :path}) path-dirs))))

(defn- plugin-runnable?
  [file plugin-type {:keys [windows? which-fn executable-fn]}]
  (case plugin-type
    :babashka   (boolean (which-fn "bb"))
    :powershell (boolean windows?)
    :executable (boolean (executable-fn file))
    false))

(defn discover-plugins
  "Discover external `tcl-<name>` plugins from `~/.tools-clj/plugins` and `PATH`."
  ([builtin-cmds]
   (let [plugins-dir (:plugins (tools-home))]
     (discover-plugins (path-dir-entries plugins-dir)
                       {:builtin-cmds  (set (or builtin-cmds #{}))
                        :windows?      (fs/windows?)
                        :which-fn      fs/which
                        :executable-fn executable?})))
  ([dir-entries {:keys [builtin-cmds windows? which-fn executable-fn] :as opts}]
   (let [builtins (set (or builtin-cmds #{}))
         found
         (reduce
          (fn [acc {:keys [dir source]}]
            (if (and dir (fs/exists? dir) (fs/directory? dir))
              (reduce
               (fn [m f]
                 (if (fs/regular-file? f)
                   (if-let [{:keys [name type]} (parse-plugin-name (fs/file-name f) windows?)]
                     (if (and (not (contains? builtins name))
                              (not (contains? m name))
                              (plugin-runnable? f type opts))
                       (assoc m name {:name   name
                                      :path   (str (fs/absolutize f))
                                      :type   type
                                      :source source})
                       m)
                     m)
                   m))
               acc
               (sort-by #(str (fs/file-name %)) (fs/list-dir dir)))
              acc))
          {}
          dir-entries)]
     (->> (vals found)
          (sort-by :name)
          vec))))

(defn find-plugin
  "Find an external plugin entry matching `cmd-name`, or return nil."
  [cmd-name builtin-cmds]
  (first (filter #(= cmd-name (:name %)) (discover-plugins builtin-cmds))))

(defn build-plugin-cmd
  "Build the command vector to execute `plugin-entry` with `args`."
  [plugin-entry args]
  (let [arg-vec (vec (or args []))]
    (case (:type plugin-entry)
      :babashka   (into ["bb" (:path plugin-entry)] arg-vec)
      :powershell (into ["powershell" "-NoProfile" "-ExecutionPolicy" "Bypass" "-File" (:path plugin-entry)] arg-vec)
      :executable (into [(:path plugin-entry)] arg-vec)
      (throw (ex-info (str "Unsupported plugin type: " (:type plugin-entry)) {:plugin plugin-entry})))))

(defn invoke-plugin
  "Execute `plugin-entry` inheriting stdio and return its process exit code."
  [plugin-entry args]
  (let [cmd-vec (build-plugin-cmd plugin-entry args)
        proc    (p/process cmd-vec {:inherit true})]
    (:exit @proc)))

(defn run-plugin
  "Handle `tcl plugin` subcommands (`list`, `path`)."
  [{:keys [args]} builtin-cmds]
  (let [sub         (first args)
        plugins-dir (:plugins (tools-home))]
    (case sub
      (nil "list")
      (let [plugins (discover-plugins builtin-cmds)]
        (if (empty? plugins)
          (do
            (println "No external plugins found.")
            (println "Place executables named 'tcl-<name>' (or 'tcl-<name>.bb') in:" plugins-dir))
          (let [header ["Name" "Type" "Source" "Path"]
                rows   (map (fn [{:keys [name type source path]}]
                              [name (clojure.core/name type) (clojure.core/name source) path])
                            plugins)]
            (dt/draw-table (dt/create-table header rows)))))

      "path"
      (println plugins-dir)

      (throw (ex-info (str "Unknown plugin subcommand: " sub ". Supported: list, path")
                      {:subcommand sub})))))
