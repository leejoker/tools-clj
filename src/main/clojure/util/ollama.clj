(ns util.ollama
  (:gen-class)
  (:require [babashka.http-client :as http]
            [cheshire.core :as json]
            [clojure.string :as s]
            [util.log :refer [debug]]
            [util.os :refer [load-config]]))

(defn normalize-base-url
  "Strip trailing slashes from `base-url`."
  [base-url]
  (s/replace (or base-url "") #"/+$" ""))

(defn image-mime-type
  "Determine image MIME type from file path extension, defaulting to image/png."
  [image-path]
  (let [lower (s/lower-case (str (or image-path "")))]
    (cond
      (or (s/ends-with? lower ".jpg")
          (s/ends-with? lower ".jpeg")) "image/jpeg"
      (s/ends-with? lower ".webp")       "image/webp"
      (s/ends-with? lower ".gif")        "image/gif"
      :else                              "image/png")))

(defn get-token
  []
  (let [url (load-config :tokenUrl "")
        app-key (load-config :appKey "")
        app-secret (load-config :appSecret "")
        resp-body (json/decode
                    (:body (http/get url {:query-params {"appKey" app-key "secretKey" app-secret}}))
                    true)]
    (:accessToken (:data resp-body))))

(defn build-openai-headers
  "Build HTTP headers for OpenAI-compatible chat completion endpoints."
  [{:keys [api-key token-url api-header api-code token-fn]}]
  (cond-> {"Content-Type" "application/json"}
    (not (s/blank? api-key))
    (assoc "Authorization" (str "Bearer " api-key))

    (not (s/blank? token-url))
    (assoc "access_token" ((or token-fn get-token)))

    (not (s/blank? api-header))
    (assoc api-header (or api-code ""))))

(defn openai-message
  "Build OpenAI-compatible chat message payload with optional base64 image."
  ([prompt images] (openai-message prompt images "image/png"))
  ([prompt images mime-type]
   (let [prompt-message {:type "text" :text prompt}
         content (if (empty? images)
                   [prompt-message]
                   [prompt-message {:type      "image_url"
                                    :image_url {:url (str "data:" (or mime-type "image/png") ";base64," (first images))}}])]
     [{:role "user" :content content}])))

(defn- resolve-api-key
  []
  (let [cfg-key (load-config :apiKey "")]
    (if-not (s/blank? cfg-key)
      cfg-key
      (or (not-empty (System/getenv "OPENAI_API_KEY"))
          (not-empty (System/getenv "DEEPSEEK_API_KEY"))
          ""))))

(defn openai-generate
  "Call an OpenAI-compatible `/v1/chat/completions` endpoint."
  ([base-url model-name prompt images]
   (openai-generate base-url model-name prompt images "image/png"))
  ([base-url model-name prompt images mime-type]
   (let [url       (str (normalize-base-url base-url) "/v1/chat/completions")
         body      {:model    model-name
                    :stream   false
                    :messages (openai-message prompt images mime-type)}
         headers   (build-openai-headers {:api-key    (resolve-api-key)
                                          :token-url  (load-config :tokenUrl "")
                                          :api-header (load-config :apiHeader "")
                                          :api-code   (load-config :apiCode "")})
         resp      (http/post url {:body    (json/encode body)
                                   :headers headers})
         resp-body (json/decode (:body resp) true)
         content   (get-in resp-body [:choices 0 :message :content])]
     (debug resp-body)
     (when (nil? content)
       (throw (ex-info "OpenAI-compatible response missing message content."
                       {:url url :response resp-body})))
     content)))

(defn generate
  "Call an Ollama `/api/generate` endpoint."
  [base-url model-name prompt images]
  (let [url       (str (normalize-base-url base-url) "/api/generate")
        body      (let [default-body {:model  model-name
                                      :prompt prompt
                                      :stream false}]
                    (if (empty? images)
                      default-body
                      (assoc default-body :images images)))
        resp      (http/post url {:body (json/encode body)})
        resp-body (json/decode (:body resp) true)]
    (debug resp-body)
    (:response resp-body)))
