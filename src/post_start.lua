-- SBT_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC -Dsun.java.command=MySuperApp" sbt "runMain game.number.distributed.server.ServerApp"
-- wrk2 -t2 -c10 -d60s -R25000 -s post_start.lua http://127.0.0.1:9001/start

wrk.method = "POST"
wrk.headers["Content-Type"] = "application/json"

wrk.body = [[{
    "minNumber": 10,
    "maxNumber": 100,
    "maxNumberOfAttempts": 5
}]]