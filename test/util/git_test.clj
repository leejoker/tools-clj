(ns util.git-test
  (:require [clojure.test :refer [deftest is testing]]
            [util.git :as git]))

(deftest normalize-proxy-test
  (is (= "" (git/normalize-proxy nil)))
  (is (= "" (git/normalize-proxy "")))
  (is (= "" (git/normalize-proxy "   ")))
  (is (= "https://ghproxy.example.com/" (git/normalize-proxy "https://ghproxy.example.com")))
  (is (= "https://ghproxy.example.com/" (git/normalize-proxy "https://ghproxy.example.com///"))))

(deftest apply-and-strip-git-proxy-test
  (testing "without proxy"
    (is (= "https://github.com/a/b.git"
           (git/apply-git-proxy "https://github.com/a/b.git" "")))
    (is (= "https://github.com/a/b.git"
           (git/strip-git-proxy "https://github.com/a/b.git" ""))))

  (testing "with proxy and idempotency"
    (let [proxy "http://proxy.local:8080"
          url   "https://github.com/a/b.git"
          proxied "http://proxy.local:8080/https://github.com/a/b.git"]
      (is (= proxied (git/apply-git-proxy url proxy)))
      (is (= proxied (git/apply-git-proxy proxied (str proxy "/"))))
      (is (= url (git/strip-git-proxy proxied proxy)))
      (is (= url (git/strip-git-proxy url proxy))))))
