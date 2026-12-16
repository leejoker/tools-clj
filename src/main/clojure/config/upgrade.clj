(ns config.upgrade
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [babashka.http-client :as http]
   [cheshire.core :as json]
   [clojure.java.io :as io]
   [clojure.string :as s]
   [util.os :refer [app-version load-config]]))

(def ^:const DEFAULT_UPGRADE_REPO "leejoker/tools-clj")

(defn parse-semver
  "Parse a version string like `v0.1.2` or `0.1.2-rc1` into `[major minor patch]` ints."
  [v]
  (let [cleaned (-> (str (or v ""))
                    s/trim
                    (s/replace #"^[vV]" "")
                    (s/replace #"-.*$" ""))]
    (when (re-matches #"\d+(\.\d+){0,2}" cleaned)
      (let [parts (mapv #(Integer/parseInt %) (s/split cleaned #"\."))]
        (vec (take 3 (concat parts (repeat 0))))))))

(defn newer-version?
  "Return true if `latest` is strictly newer than `current`."
  [current latest]
  (when-let [cur-v (parse-semver current)]
    (when-let [lat-v (parse-semver latest)]
      (pos? (compare lat-v cur-v)))))

(defn platform-asset-name
  "Return the GitHub release asset filename for the given OS and architecture."
  [os-name os-arch]
  (let [os-l   (s/lower-case (or os-name ""))
        arch-l (s/lower-case (or os-arch ""))
        amd64? (or (= arch-l "amd64") (= arch-l "x86_64"))
        arm64? (or (= arch-l "aarch64") (= arch-l "arm64"))]
    (cond
      (and (s/includes? os-l "linux") amd64?) "tcl-linux-amd64"
      (and (s/includes? os-l "mac") arm64?)   "tcl-darwin-arm64"
      (and (s/includes? os-l "win") amd64?)   "tcl-windows-amd64.exe"
      :else nil)))

(defn select-release-asset
  "Find the release asset map matching `asset-name`."
  [release asset-name]
  (first (filter #(= (:name %) asset-name) (:assets release))))

(defn native-executable-path
  "Return the current native executable path when not running via `java`."
  []
  (when-let [cmd (.orElse (.command (.info (java.lang.ProcessHandle/current))) nil)]
    (let [fname (s/lower-case (str (fs/file-name cmd)))]
      (when-not (s/starts-with? fname "java")
        cmd))))

(defn fetch-latest-release
  "Fetch latest GitHub release metadata for `repo` (`owner/name`)."
  [repo]
  (let [url  (str "https://api.github.com/repos/" repo "/releases/latest")
        resp (http/get url {:headers {"Accept"     "application/vnd.github+json"
                                      "User-Agent" "tools-clj"}})]
    (json/decode (:body resp) true)))

(defn download-to-file!
  "Download `url` to `target-path` via streaming HTTP GET."
  [url target-path]
  (let [resp (http/get url {:as      :stream
                            :headers {"User-Agent" "tools-clj"}})]
    (with-open [in (:body resp)]
      (io/copy in (fs/file target-path)))))

(defn replace-binary!
  "Atomically replace `target-path` with `tmp-path`, preserving permissions on Unix."
  [tmp-path target-path]
  (when-not (fs/windows?)
    (fs/set-posix-file-permissions tmp-path "rwxr-xr-x"))
  (let [bak-path (fs/path (str target-path ".bak"))]
    (when (fs/exists? bak-path)
      (fs/delete-if-exists bak-path))
    (when (fs/exists? target-path)
      (fs/move target-path bak-path {:replace-existing true}))
    (try
      (fs/move tmp-path target-path {:replace-existing true})
      (catch Exception e
        (when (fs/exists? bak-path)
          (fs/move bak-path target-path {:replace-existing true}))
        (throw e)))
    (try
      (fs/delete-if-exists bak-path)
      (catch Exception _ nil))))

(defn run-upgrade
  "Handle `tcl upgrade [--check] [--force] [--repo owner/name] [--output path]`."
  [{:keys [opts]}]
  (let [repo    (or (:repo opts) (load-config :upgradeRepo DEFAULT_UPGRADE_REPO))
        current (app-version)
        release (fetch-latest-release repo)
        latest  (or (:tag_name release) "")]
    (println "Current version:" current)
    (println "Latest version: " latest)
    (if (:check opts)
      (if (newer-version? current latest)
        (println "Update available! Run 'tcl upgrade' to install" latest)
        (println "Already up to date."))
      (if-not (or (:force opts) (newer-version? current latest))
        (println "Already up to date.")
        (let [asset-name (platform-asset-name (System/getProperty "os.name")
                                              (System/getProperty "os.arch"))
              asset      (when asset-name (select-release-asset release asset-name))
              target     (or (:output opts) (native-executable-path))]
          (when-not asset
            (throw (ex-info (str "No release asset found for " (or asset-name "this platform")
                                 ". Visit: " (:html_url release))
                            {:asset-name asset-name :url (:html_url release)})))
          (when-not target
            (throw (ex-info "Running in JVM mode; pass --output <path> to download the binary." {})))
          (let [target-abs (fs/absolutize target)
                parent-dir (fs/parent target-abs)
                _          (when parent-dir (fs/create-dirs parent-dir))
                tmp-file   (fs/path (or parent-dir ".") (str ".tcl-upgrade-" (System/currentTimeMillis) ".tmp"))]
            (try
              (println "Downloading" (:name asset) "...")
              (download-to-file! (:browser_download_url asset) tmp-file)
              (replace-binary! tmp-file target-abs)
              (println "Upgraded tcl to" latest "at" (str target-abs))
              (finally
                (when (fs/exists? tmp-file)
                  (fs/delete-if-exists tmp-file))))))))))
