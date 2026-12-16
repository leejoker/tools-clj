(ns util.brew
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [babashka.process :refer [shell]]
   [clojure.string :as s]))

(defn brew-installed?
  "Return true when Homebrew (`brew`) is available on PATH."
  []
  (boolean (fs/which "brew")))

(defn build-brew-cmd
  "Build a vector of brew command vectors for the given action and optional package name."
  [action pkg-name]
  (let [pkg-str (when (some? pkg-name) (s/trim (str pkg-name)))]
    (case action
      :list    [["brew" "list"]]
      :install (if (or (nil? pkg-name) (true? pkg-name) (s/blank? pkg-str))
                 (throw (ex-info "Package name is required for install." {:action action}))
                 [["brew" "install" pkg-str]])
      :remove  (if (or (nil? pkg-name) (true? pkg-name) (s/blank? pkg-str))
                 (throw (ex-info "Package name is required for remove." {:action action}))
                 [["brew" "uninstall" pkg-str]])
      :update  (if (or (nil? pkg-name) (true? pkg-name) (= "all" pkg-str) (s/blank? pkg-str))
                 [["brew" "update"] ["brew" "upgrade"]]
                 [["brew" "update"] ["brew" "upgrade" pkg-str]])
      :clean   [["brew" "cleanup" "--prune=all"]]
      (throw (ex-info (str "Unknown brew action: " action) {:action action})))))

(defn run-brew-action
  "Verify brew is installed and execute the command sequence for `action`."
  [action pkg-name]
  (if-not (brew-installed?)
    (do
      (println "Homebrew is not installed. Run 'tcl pkg --self-install' first.")
      :not-installed)
    (let [cmds (build-brew-cmd action pkg-name)]
      (doseq [cmd-args cmds]
        (apply shell cmd-args))
      :ok)))

(defn install-brew
  "Install Homebrew using the official install script if not already present."
  [_]
  (if (brew-installed?)
    (println "Homebrew is already installed.")
    (shell "/bin/bash" "-c"
           "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)")))

(defn unregistry-shims
  "Inform the user that Homebrew manages its own PATH/shims on Unix."
  [_]
  (println "Homebrew manages its own PATH/shims on macOS/Linux; nothing to unregister."))

(defn list-app
  "List all installed Homebrew packages."
  [_]
  (run-brew-action :list nil))

(defn install-app
  "Install a Homebrew package."
  [{:keys [options]}]
  (run-brew-action :install options))

(defn uninstall-app
  "Uninstall a Homebrew package."
  [{:keys [options]}]
  (run-brew-action :remove options))

(defn update-app
  "Update Homebrew and upgrade all or a specific package."
  [{:keys [options]}]
  (run-brew-action :update options))

(defn clean-brew
  "Clean Homebrew cache and old versions."
  [_]
  (run-brew-action :clean nil))
