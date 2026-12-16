(ns util.os-test
  (:require [babashka.fs :as fs]
            [clojure.test :refer [deftest is testing]]
            [util.os :as os]))

(deftest equal-ignore-case-test
  (is (true? (os/equal-ignore-case? "FooBar" "foobar")))
  (is (false? (os/equal-ignore-case? "foo" "bar"))))

(deftest config-roundtrip-and-base64-test
  (let [tmp-dir (fs/create-temp-dir {:prefix "tcl-os-test"})
        sample  (fs/path tmp-dir "hello.txt")]
    (try
      (spit (str sample) "hello")
      (is (= "aGVsbG8=" (os/base64-encode sample)))

      (with-redefs [os/env-path (constantly tmp-dir)]
        (is (nil? (os/config-json)))
        (is (= "fallback" (os/load-config :missing "fallback")))
        (os/save-config-file {:debug true :gitProxy "https://proxy.test/"})
        (is (= {:debug true :gitProxy "https://proxy.test/"} (os/config-json)))
        (is (true? (os/load-config :debug false)))
        (is (= "https://proxy.test/" (os/load-config :gitProxy ""))))
      (finally
        (fs/delete-tree tmp-dir)))))

(deftest app-version-test
  (is (not= "unknown" (os/app-version)))
  (is (= "0.0.2" (os/app-version))))
