(ns cmd.core
  (:gen-class)
  (:require
   [babashka.cli :as cli]
   [babashka.fs :as fs]
   [config.cli-spec :refer [cli-args known-commands print-help]]
   [plugins.loader :as plugin-loader]
   [util.global :refer [stack-trace]]
   [util.log :refer [log]]
   [util.os :refer [app-version env-path]]))

(defn handle-unknown-command
  [args]
  (binding [*out* *err*]
    (println "Unknown command:" (first args)))
  (print-help nil)
  1)

(defn- subcommand-help?
  [cmd rest-args]
  (and (contains? known-commands cmd)
       (or (some #{"help" "--help"} rest-args)
           (= rest-args ["-h"]))))

(defn dispatch-cli
  "Dispatch CLI arguments and return process exit code (0 on success, 1 on failure)."
  [args]
  (let [arg-vec (vec (or args []))
        cmd1    (first arg-vec)
        rest-a  (subvec arg-vec (min 1 (count arg-vec)))]
    (cond
      (or (empty? arg-vec)
          (#{"help" "-h" "--help"} cmd1))
      (do
        (print-help)
        0)

      (#{"version" "-v" "--version"} cmd1)
      (do
        (println (str "tcl " (app-version)))
        0)

      (subcommand-help? cmd1 rest-a)
      (do
        (print-help cmd1)
        0)

      (not (contains? known-commands cmd1))
      (if-let [plugin (plugin-loader/find-plugin cmd1 known-commands)]
        (plugin-loader/invoke-plugin plugin rest-a)
        (handle-unknown-command arg-vec))

      :else
      (try
        (cli/dispatch cli-args arg-vec)
        0
        (catch Exception e
          (let [log-path  (str (fs/absolutize (fs/path (env-path) "error.log")))
                error-msg (str e (System/lineSeparator) (stack-trace e))]
            (log error-msg :error log-path)
            (binding [*out* *err*]
              (println "Error:" (or (ex-message e) (.getMessage e) (str e))))
            1))))))

(defn -main
  [& args]
  (let [exit-code (dispatch-cli args)]
    (when-not (zero? exit-code)
      (System/exit exit-code))))
