* install mkcert and openssl
```bash
winget install mkcert
```
* install mkcert in the system trust store: 
```bash
mkcert -install
```
* create certs
```bash
mkcert -key-file key.pem -cert-file cert.pem localhost 127.0.0.1
```
* create a p12 file (no pw)
```bash
openssl pkcs12 -export -out keystore.p12 -inkey key.pem -in cert.pem -name localhost
```
