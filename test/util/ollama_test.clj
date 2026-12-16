(ns util.ollama-test
  (:require [clojure.test :refer [deftest is testing]]
            [util.ollama :as ollama]))

(deftest normalize-base-url-test
  (is (= "http://127.0.0.1:11434" (ollama/normalize-base-url "http://127.0.0.1:11434/")))
  (is (= "https://api.deepseek.com" (ollama/normalize-base-url "https://api.deepseek.com///"))))

(deftest image-mime-type-test
  (is (= "image/png" (ollama/image-mime-type "shot.png")))
  (is (= "image/jpeg" (ollama/image-mime-type "photo.JPG")))
  (is (= "image/jpeg" (ollama/image-mime-type "photo.jpeg")))
  (is (= "image/webp" (ollama/image-mime-type "pic.webp")))
  (is (= "image/gif" (ollama/image-mime-type "anim.gif")))
  (is (= "image/png" (ollama/image-mime-type nil))))

(deftest openai-message-test
  (is (= [{:role "user" :content [{:type "text" :text "hello"}]}]
         (ollama/openai-message "hello" [])))
  (is (= [{:role    "user"
           :content [{:type "text" :text "ocr"}
                     {:type "image_url" :image_url {:url "data:image/jpeg;base64,QUJD"}}]}]
         (ollama/openai-message "ocr" ["QUJD"] "image/jpeg"))))

(deftest build-openai-headers-test
  (testing "standard Bearer auth without custom tokenUrl"
    (is (= {"Content-Type"  "application/json"
            "Authorization" "Bearer sk-123"}
           (ollama/build-openai-headers {:api-key "sk-123"}))))

  (testing "custom tokenUrl and apiHeader"
    (is (= {"Content-Type"  "application/json"
            "Authorization" "Bearer sk-123"
            "access_token"  "tok-999"
            "X-App-Code"    "code-1"}
           (ollama/build-openai-headers {:api-key    "sk-123"
                                         :token-url  "https://auth.example.com/token"
                                         :token-fn   (constantly "tok-999")
                                         :api-header "X-App-Code"
                                         :api-code   "code-1"})))))
