# SOA

```sh
payara7/bin/asadmin create-domain --nopassword movie-service
payara7/bin/asadmin create-domain --portbase 10000 --nopassword oscar-service

payara7/bin/asadmin start-domain movie-service
payara7/bin/asadmin list-domains

payara7/bin/asadmin add-library deploy/postgresql-42.7.14.jar
payara7/bin/asadmin restart-domain movie-service
payara7/bin/asadmin list-libraries

payara7/bin/asadmin create-jdbc-connection-pool --datasourceclassname org.postgresql.ds.PGSimpleDataSource --restype javax.sql.DataSource --property user=movies:password=movies:serverName=localhost:portNumber=5432:databaseName=movies movies-pool
payara7/bin/asadmin create-jdbc-resource --connectionpoolid movies-pool jdbc/movies

payara7/bin/asadmin ping-connection-pool movies-pool

payara7/bin/asadmin --port 4848 set configs.config.server-config.network-config.network-listeners.network-listener.http-listener-1.enabled=false

keytool -delete -alias s1as -keystore payara7/glassfish/domains/oscar-service/config/keystore.p12 -storepass changeit
keytool -genkeypair -alias s1as -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=localhost, OU=Payara, O=Payara Foundation, L=Great Malvern, ST=Worcestershire, C=UK" -ext san=dns:localhost,ip:127.0.0.1 -keystore payara7/glassfish/domains/oscar-service/config/keystore.p12 -storepass changeit

keytool -exportcert -alias s1as -keystore payara7/glassfish/domains/movie-service/config/keystore.p12 -storepass changeit -file movie-service.cer
keytool -importcert -noprompt -alias movie-service -file movie-service.cer -keystore payara7/glassfish/domains/oscar-service/config/cacerts.p12 -storepass changeit

payara7/bin/asadmin restart-domain movie-service
```

------------------------------------------------------------------------------------------------------------------------

```sh

# модули
~/payara7/bin/asadmin --port 25048 list-sub-components movie-service

# ejb
~/payara7/bin/asadmin --port 25048 list-sub-components --appname movie-service movie-service-ejb.jar
~/payara7/bin/asadmin --port 25048 get --monitor 'server.applications.movie-service.*.MovieService.bean-pool.*'

# ejb pool
~/payara7/bin/asadmin --port 25048 get --monitor 'server.applications.movie-service.*.MovieService.bean-pool.*' | awk -F'bean-pool[.]' '/numbeansinpool-(current|highwatermark|lowerbound|upperbound) =/ {print $2}'
sed -n '/<bean-pool>/,/<\/bean-pool>/p' ~/payara7/glassfish/domains/movie-service/applications/movie-service/movie-service-ejb_jar/META-INF/payara-ejb-jar.xml
```

```sh
# before
~/payara7/bin/asadmin --port 25048 get --monitor 'server.applications.movie-service.*.MovieService.bean-pool.*' | awk -F'bean-pool[.]' '/numbeansinpool-(current|highwatermark) =/ {print $2}'

# test + after
pids=
for i in 1 2 3 4 5 6 7 8; do
  curl -fsS --max-time 12 \
    --cacert ~/public_html/soa/movie-service.crt \
    -o /dev/null -w "Запрос $i: HTTP %{http_code}\n" \
    'https://localhost:25081/movies?size=50' &
  pids="$pids $!"
done

for pid in $pids; do
  wait "$pid"
done

~/payara7/bin/asadmin --port 25048 get --monitor  'server.applications.movie-service.*.MovieService.bean-pool.*' | awk -F'bean-pool[.]' '/numbeansinpool-(current|highwatermark) =/ {print $2}'

# after pool decrease

sleep 30

~/payara7/bin/asadmin --port 25048 get --monitor 'server.applications.movie-service.*.MovieService.bean-pool.*' | awk -F'bean-pool[.]' '/numbeansinpool-(current|highwatermark) =/ {print $2}'
```


```sh
haproxy_stats() {
  printf 'show stat\n' | nc -U -w 2 ~/haproxy/haproxy.sock |
    awk -F, '$1 == "oscar_instances" && ($2 == "oscar1" || $2 == "oscar2") {
      printf "%s: %s, lbtot=%s\n", $2, $18, $31
    }'
}

# before
haproxy_stats

# test
for i in 1 2 3 4 5 6 7 8; do
  curl --noproxy '*' -fsS --max-time 12 \
    --cacert ~/tls/oscar-service.crt \
    -X OPTIONS -o /dev/null -w "Запрос $i: HTTP %{http_code}\n" \
    'https://localhost:25481/oscar/movies/reward-r' || break
done

# after
haproxy_stats
```
