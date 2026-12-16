(ns util.image-util-test
  (:require [babashka.fs :as fs]
            [clojure.test :refer [deftest is testing]]
            [util.image-util :as img]))

(def ^:private minimal-png-bytes
  (byte-array
   (map unchecked-byte
        [0x89 0x50 0x4E 0x47 0x0D 0x0A 0x1A 0x0A
         0x00 0x00 0x00 0x00 0x49 0x45 0x4E 0x44 0xAE 0x42 0x60 0x82])))

(deftest bytes-to-hex-test
  (is (= "0x89 0x50 0x4E 0x47"
         (img/bytes->hex (byte-array (map unchecked-byte [0x89 0x50 0x4E 0x47]))))))

(deftest png-validation-test
  (testing "header and IEND validation"
    (is (true? (img/png-header-valid? minimal-png-bytes)))
    (is (true? (img/png-iend-valid? minimal-png-bytes)))
    (is (false? (img/png-header-valid? (byte-array [0x00 0x01 0x02 0x03 0x04 0x05 0x06 0x07])))))

  (testing "png-valid? on temporary files"
    (let [tmp-dir     (fs/create-temp-dir {:prefix "tcl-img-test"})
          valid-file  (fs/path tmp-dir "valid.png")
          bad-file    (fs/path tmp-dir "bad.png")]
      (try
        (fs/write-bytes valid-file minimal-png-bytes)
        (fs/write-bytes bad-file (.getBytes "not a png"))
        (is (true? (img/png-valid? valid-file)))
        (is (false? (img/png-valid? bad-file)))
        (finally
          (fs/delete-tree tmp-dir))))))
