(ns console.eol-test
  (:require [babashka.fs :as fs]
            [clojure.test :refer [deftest is testing]]
            [console.eol :as eol]))

(deftest change-eol-test
  (is (= "a\nb\nc\n" (eol/change-eol "a\r\nb\rc\n" "LF")))
  (is (= "a\r\nb\r\nc\r\n" (eol/change-eol "a\nb\rc\r\n" "CRLF")))
  (is (= "a\r\nb" (eol/change-eol "a\r\nb" nil))))

(deftest same-extension-test
  (is (true? (eol/same-extension? (fs/path "a.txt") nil)))
  (is (true? (eol/same-extension? (fs/path "a.txt") "txt")))
  (is (false? (eol/same-extension? (fs/path "a.md") "txt"))))

(deftest handle-file-test
  (let [tmp-dir (fs/create-temp-dir {:prefix "tcl-eol-test"})
        f       (fs/path tmp-dir "sample.txt")]
    (try
      (spit (str f) "line1\r\nline2\r\n")
      (eol/handle-file (eol/->ZeolConfig f "LF" "txt" false))
      (is (= "line1\nline2\n" (slurp (str f))))
      (finally
        (fs/delete-tree tmp-dir)))))
