(ns config.project-template-test
  (:require [babashka.fs :as fs]
            [clojure.string :as s]
            [clojure.test :refer [deftest is testing]]
            [config.project-template :as pt]))

(deftest overwrite-template-content-test
  (is (= "org.acme/demo-app 21"
         (pt/overwrite-template-content "${groupId}/${artifactId} ${jdkVersion}"
                                        {:groupId "org.acme" :artifactId "demo-app" :jdkVersion "21"}))))

(deftest load-template-offline-test
  (doseq [tl ["core.clj.tl" "deps.edn.tl" "build.clj.tl" "compile.tl" "clean.tl"]]
    (is (not (s/blank? (pt/load-template tl))))))

(deftest create-project-offline-test
  (let [tmp-dir (fs/create-temp-dir {:prefix "tcl-new-test"})]
    (try
      (pt/create-project {:args ["demo-app"]
                          :opts {:group-id    "com.acme"
                                 :jdk-version "21"
                                 :target-dir  (str tmp-dir)}})
      (let [proj (fs/path tmp-dir "demo-app")]
        (is (fs/exists? (fs/path proj "VERSION")))
        (is (fs/exists? (fs/path proj "deps.edn")))
        (is (fs/exists? (fs/path proj "build.clj")))
        (is (fs/exists? (fs/path proj "src" "main" "clojure" "core.clj")))
        (is (fs/exists? (fs/path proj "scripts" "compile")))
        (is (fs/exists? (fs/path proj "scripts" "clean")))
        (is (s/includes? (slurp (str (fs/path proj "build.clj"))) "com.acme/demo-app"))
        (is (s/includes? (slurp (str (fs/path proj "build.clj"))) "\"21\"")))
      (finally
        (fs/delete-tree tmp-dir)))))
