(ns util.draw-table-test
  (:require [clojure.test :refer [deftest is testing]]
            [util.draw-table :as dt]))

(deftest column-width-test
  (testing "ASCII, CJK, and ANSI colored strings"
    (is (= 5 (dt/column-width "hello")))
    (is (= 4 (dt/column-width "中文")))
    (is (= 9 (dt/column-width "hi中文abc")))
    (is (= 5 (dt/column-width "\033[92mhello\033[0m")))
    (is (= 4 (dt/column-width "\033[35m目录\033[0m")))))

(deftest column-sub-test
  (testing "truncate string respecting display width"
    (is (= "hel" (dt/column-sub "hello" 3 0 "")))
    (is (= "中" (dt/column-sub "中文" 3 0 "")))
    (is (= "中文" (dt/column-sub "中文测试" 4 0 "")))))

(deftest create-table-and-draw-line-test
  (let [table (dt/create-table ["Name" "Type"]
                               [["abc" "File"]
                                ["中文名" "Directory"]])]
    (is (= [6 9] (vec (:max-width table))))
    (is (= "|  abc     |  File       |"
           (dt/draw-line (:max-width table) ["abc" "File"] nil)))))
