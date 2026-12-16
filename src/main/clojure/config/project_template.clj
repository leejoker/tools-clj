(ns config.project-template
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [babashka.http-client :as http]
   [clojure.java.io :as io]
   [clojure.string :as s]
   [util.os :refer [load-config]]))

(def ^:const DEFAULT_TEMPLATE_BASE_URL
  "https://gitee.com/monkeyNaive/tools-clj/raw/main/src/main/resources/")

(defn fetch-remote-template
  [template-name]
  (let [base-url (load-config :templateBaseUrl DEFAULT_TEMPLATE_BASE_URL)
        norm-url (if (s/ends-with? base-url "/") base-url (str base-url "/"))
        resp     (http/get (str norm-url template-name))]
    (:body resp)))

(defn load-template
  "Load a `.tl` template from bundled classpath resources first, or remotely when `:remote` is true."
  ([template-name] (load-template template-name {}))
  ([template-name {:keys [remote]}]
   (if remote
     (fetch-remote-template template-name)
     (if-let [res (io/resource template-name)]
       (slurp res)
       (fetch-remote-template template-name)))))

(defn create-project-structure
  [path]
  (let [script-dir     (fs/path path "scripts")
        script-compile (fs/path script-dir "compile")
        script-clean   (fs/path script-dir "clean")
        src-dir        (fs/path path "src" "main" "clojure")
        src-resources  (fs/path path "src" "main" "resources")
        core           (fs/path src-dir "core.clj")
        readme         (fs/path path "README.md")
        ignore         (fs/path path ".gitignore")
        version-file   (fs/path path "VERSION")
        build          (fs/path path "build.clj")
        deps           (fs/path path "deps.edn")
        dirs           [script-dir src-dir src-resources]
        files          [script-compile script-clean core readme ignore version-file build deps]]
    ;; 创建目录
    (doseq [dir dirs]
      (when-not (fs/exists? dir)
        (fs/create-dirs dir)))
    ;; 创建文件
    (doseq [file files]
      (when-not (fs/exists? file)
        (fs/create-file file)))
    (spit (str version-file) "1.0.0-SNAPSHOT\n")
    (when-not (fs/windows?)
      (doseq [script [script-compile script-clean]]
        (fs/set-posix-file-permissions script "rwxr-xr-x")))))

(defn overwrite-template-content
  "overwrite the template with args"
  [content kv-map]
  (reduce (fn [acc [k v]]
            (s/replace acc (str "${" (name k) "}") (str v)))
          content
          kv-map))

(defn add-config
  ([config-name path f opt]
   (add-config config-name path f opt {}))
  ([config-name path f opt template-opts]
   (let [template-name   (str config-name ".tl")
         ^String content (load-template template-name template-opts)
         ^String rewrite-content (when f (f content opt))
         file-path       (fs/path path config-name)]
     (if (nil? rewrite-content)
       (fs/write-bytes file-path (.getBytes (String. content)))
       (fs/write-bytes file-path (.getBytes (String. rewrite-content)))))))

(defn ask-get-input
  [ask]
  (println ask)
  (read-line))

(defn read-user-input
  ([project-name] (read-user-input project-name {}))
  ([project-name opts]
   (let [group-id    (or (:group-id opts) (ask-get-input "Project groupId: "))
         jdk-version (or (:jdk-version opts) (ask-get-input "JDK Version(11 17 21): "))]
     {:groupId       (if (s/blank? group-id) "com.example" group-id)
      :artifactId    project-name
      :version       "1.0.0-SNAPSHOT"
      :jdkVersion    (if (s/blank? (str jdk-version)) "21" (str jdk-version))
      :nameSpaces    "core"
      :mainNameSpace "core"})))

(defn create-project
  [{:keys [opts args]}]
  (let [project-name (first args)]
    (when (s/blank? project-name)
      (throw (ex-info "Project name is required. Usage: tcl new <project-name> [options]" {})))
    (let [base-dir      (or (:target-dir opts) ".")
          path          (fs/path base-dir project-name)
          opt-map       (read-user-input project-name opts)
          template-opts {:remote (boolean (:remote opts))}]
      (create-project-structure path)
      (add-config "core.clj" (fs/path path "src" "main" "clojure") nil opt-map template-opts)
      (add-config "deps.edn" path nil opt-map template-opts)
      (add-config "build.clj" path overwrite-template-content opt-map template-opts)
      (add-config "compile" (fs/path path "scripts") overwrite-template-content opt-map template-opts)
      (add-config "clean" (fs/path path "scripts") overwrite-template-content opt-map template-opts)
      (println "Created project at" (str (fs/absolutize path))))))
