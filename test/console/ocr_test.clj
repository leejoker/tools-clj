(ns console.ocr-test
  (:require [clojure.test :refer [deftest is testing]]
            [console.ocr :as ocr]))

(deftest handle-ocr-content-test
  (is (= "hello\nworld" (ocr/handle-ocr-content "```txt\nhello\nworld\n```\n")))
  (is (= "plain text" (ocr/handle-ocr-content "plain text\n")))
  (is (= "" (ocr/handle-ocr-content nil))))

(deftest load-ocr-config-test
  (let [cfg (ocr/load-ocr-config)]
    (is (string? (:tesseract-path cfg)))
    (is (pos? (:timeout-sec cfg)))
    (is (some? (:model-type cfg)))))

(deftest detect-screenshot-cmd-test
  (testing "Snipaste takes priority when present"
    (is (= ["snipaste" "snip" "-o" "/tmp/ocr.png"]
           (ocr/detect-screenshot-cmd "snipaste" "/tmp/ocr.png" "Linux" #(= % "snipaste")))))

  (testing "macOS fallback to screencapture"
    (is (= ["screencapture" "-i" "/tmp/ocr.png"]
           (ocr/detect-screenshot-cmd "snipaste" "/tmp/ocr.png" "Mac OS X" (constantly nil)))))

  (testing "Linux fallbacks"
    (is (= ["flameshot" "gui" "--path" "/tmp/ocr.png"]
           (ocr/detect-screenshot-cmd "snipaste" "/tmp/ocr.png" "Linux" #(= % "flameshot"))))
    (is (= ["scrot" "-s" "/tmp/ocr.png"]
           (ocr/detect-screenshot-cmd "snipaste" "/tmp/ocr.png" "Linux" #(= % "scrot"))))
    (is (nil? (ocr/detect-screenshot-cmd "snipaste" "/tmp/ocr.png" "Linux" (constantly nil))))))
