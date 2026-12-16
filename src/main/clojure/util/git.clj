(ns util.git
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [clojure.string :as s]
   [util.os :refer [delete-dir load-config]])
  (:import
   [org.eclipse.jgit.api Git]
   [org.eclipse.jgit.lib TextProgressMonitor]))

(defn normalize-proxy
  "Normalize a git proxy URL prefix to end with a single slash, or return empty string."
  [proxy]
  (let [trimmed (s/trim (or proxy ""))]
    (if (s/blank? trimmed)
      ""
      (str (s/replace trimmed #"/+$" "") "/"))))

(defn apply-git-proxy
  "Prepend configured `:gitProxy` prefix to `url` when non-blank and not already applied."
  ([url] (apply-git-proxy url (load-config :gitProxy "")))
  ([url proxy]
   (let [norm-proxy (normalize-proxy proxy)]
     (if (or (s/blank? norm-proxy)
             (s/starts-with? (str url) norm-proxy))
       url
       (str norm-proxy url)))))

(defn strip-git-proxy
  "Strip configured `:gitProxy` prefix from `url` for readable log output."
  ([url] (strip-git-proxy url (load-config :gitProxy "")))
  ([url proxy]
   (let [norm-proxy (normalize-proxy proxy)]
     (if (and (not (s/blank? norm-proxy))
              (s/starts-with? (str url) norm-proxy))
       (subs (str url) (count norm-proxy))
       (str url)))))

(defn clone-repo
  ([url dir retry-times]
   (System/setProperty "native.encoding" "UTF-8")
   (let [git           (Git/cloneRepository)
         display-url   (strip-git-proxy url)
         non-empty-dir (and (fs/exists? dir) (> (count (filter #(not (fs/hidden? %)) (fs/list-dir dir))) 0))]
     (if non-empty-dir
       nil
       (do
         (when (fs/exists? dir)
           (delete-dir dir))
         (println "Clone" display-url "to" (str dir))
         (try (with-open [g (-> git
                                (.setURI url)
                                (.setDirectory (fs/file dir))
                                (.setCloneAllBranches false)
                                (.setDepth 1)
                                (.setProgressMonitor (TextProgressMonitor.))
                                (.call))]
                g)
              (catch Exception e
                (println "Retry" retry-times "times")
                (if (> retry-times 3)
                  (println "Clone" display-url "to" (str dir) "failed:" e)
                  (clone-repo url dir (inc retry-times)))))))))
  ([{:keys [args]}]
   (if (empty? args)
     (println "git repository url cannot be empty")
     (let [url       (apply-git-proxy (first args))
           repo      (last (s/split (first args) #"/"))
           repo-name (if (s/includes? repo ".git") (s/replace repo ".git" "") repo)]
       (if (= (count args) 1)
         (clone-repo url (fs/absolutize (fs/path repo-name)) 0)
         (clone-repo url (fs/absolutize (fs/path (second args))) 0))))))
