(ns plugins.change-jetbrains-path-test
  (:require [babashka.fs :as fs]
            [clojure.string :as s]
            [clojure.test :refer [deftest is testing]]
            [plugins.change-jetbrains-path :as cjp]))

(deftest modify-properties-test
  (let [tmp-dir  (fs/create-temp-dir {:prefix "tcl-cjp-test"})
        apps-dir (fs/path tmp-dir "apps")
        bin-dir  (fs/path apps-dir "IDEA" "bin")
        prop     (fs/path bin-dir "idea.properties")
        cfg-dir  (str (fs/path tmp-dir "tool-data"))]
    (try
      (fs/create-dirs bin-dir)
      (spit (str prop)
            (s/join "\n"
                    ["# idea.config.path=${user.home}/.IdeaIC/config"
                     "# idea.system.path=${user.home}/.IdeaIC/system"
                     "# idea.plugins.path=${idea.config.path}/plugins"
                     "# idea.log.path=${idea.system.path}/log"]))
      (let [cfg (cjp/->Config (str apps-dir) cfg-dir)]
        (is (= 1 (count (cjp/find-properties-files cfg))))
        (cjp/modify-properties cfg)
        (let [updated (slurp (str prop))]
          (is (s/includes? updated (str "idea.config.path=" cfg-dir)))
          (is (s/includes? updated (str "idea.system.path=" cfg-dir)))
          (is (s/includes? updated "\nidea.plugins.path="))
          (is (s/includes? updated "\nidea.log.path="))))
      (finally
        (fs/delete-tree tmp-dir)))))
