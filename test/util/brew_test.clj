(ns util.brew-test
  (:require [clojure.test :refer [deftest is testing]]
            [util.brew :as brew]))

(deftest build-brew-cmd-test
  (testing "valid actions"
    (is (= [["brew" "list"]] (brew/build-brew-cmd :list nil)))
    (is (= [["brew" "install" "jq"]] (brew/build-brew-cmd :install "jq")))
    (is (= [["brew" "uninstall" "jq"]] (brew/build-brew-cmd :remove "jq")))
    (is (= [["brew" "update"] ["brew" "upgrade"]] (brew/build-brew-cmd :update "all")))
    (is (= [["brew" "update"] ["brew" "upgrade"]] (brew/build-brew-cmd :update true)))
    (is (= [["brew" "update"] ["brew" "upgrade" "git"]] (brew/build-brew-cmd :update "git")))
    (is (= [["brew" "cleanup" "--prune=all"]] (brew/build-brew-cmd :clean nil))))

  (testing "missing package name or unknown action throws"
    (is (thrown? clojure.lang.ExceptionInfo (brew/build-brew-cmd :install nil)))
    (is (thrown? clojure.lang.ExceptionInfo (brew/build-brew-cmd :install true)))
    (is (thrown? clojure.lang.ExceptionInfo (brew/build-brew-cmd :remove "")))
    (is (thrown? clojure.lang.ExceptionInfo (brew/build-brew-cmd :unknown nil)))))
