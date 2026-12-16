(ns console.ls-test
  (:require [clojure.test :refer [deftest is testing]]
            [console.ls :as ls]))

(deftest readable-len-test
  (is (= "0" (ls/readable-len 0)))
  (is (= "512 Byte" (ls/readable-len 512)))
  (is (= "2 KB" (ls/readable-len 2048)))
  (is (= "3 MB" (ls/readable-len (* 3 1024 1024))))
  (is (= "1 GB" (ls/readable-len (* 1024 1024 1024)))))

(deftest handle-col-width-test
  (is (= "abc" (ls/handle-col-width "abc")))
  (let [long-name (apply str (repeat 80 "a"))
        truncated (ls/handle-col-width long-name)]
    (is (.endsWith truncated "..."))))

(deftest file-sort-and-hidden-test
  (let [items [["b.txt" "File" "10 Byte" "2025-01-01 00:00:00" "2025-01-01 00:00:00" false 10]
               [".git" "Directory" " " "2025-01-01 00:00:00" "2025-01-01 00:00:00" true 0]
               ["a.txt" "File" "20 Byte" "2025-01-02 00:00:00" "2025-01-02 00:00:00" false 20]]]
    (is (= ["b.txt" "a.txt"]
           (map first (ls/without-hidden-files items))))
    (is (= ["a.txt" "b.txt"]
           (map first (ls/handle-file-sort items {:filename-asc true}))))
    (is (= ["a.txt" "b.txt" ".git"]
           (map first (ls/handle-file-sort items {:all true :size-desc true}))))))
