(ns plugins.pkg
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [util.brew :as brew]
   [util.scoop :as scoop]))

(defmulti pkg-runner :cmd)

(defn cmd-runner
  [win-f unix-f param]
  (if (fs/windows?)
    (win-f param)
    (unix-f param)))

(defmethod pkg-runner :self-install
  [_]
  (cmd-runner scoop/install-scoop brew/install-brew nil))

(defmethod pkg-runner :unregistry
  [_]
  (cmd-runner scoop/unregistry-shims brew/unregistry-shims nil))

(defmethod pkg-runner :list
  [_]
  (cmd-runner scoop/list-app brew/list-app nil))

(defmethod pkg-runner :install
  [pkg-name]
  (cmd-runner scoop/install-app brew/install-app pkg-name))

(defmethod pkg-runner :remove
  [pkg-name]
  (cmd-runner scoop/uninstall-app brew/uninstall-app pkg-name))

(defmethod pkg-runner :update
  [pkg-name]
  (cmd-runner scoop/update-app brew/update-app pkg-name))

(defmethod pkg-runner :clean
  [pkg-name]
  (cmd-runner scoop/clean-scoop brew/clean-brew pkg-name))

(defmethod pkg-runner :default
  [_]
  (println "Unknown or missing command."))

(defn pkg-run
  [{:keys [opts]}]
  (if (empty? opts)
    (println "Missing pkg option. Run 'tcl pkg --help' for usage.")
    (doseq [k (keys opts)]
      (let [pkg-args {:cmd k :options (k opts)}]
        (pkg-runner pkg-args)))))
