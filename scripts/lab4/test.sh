#!/bin/sh
set -eu
exec /usr/local/bin/python3.11 -u - <<'PY'
import json
import ssl
import sys
import uuid
import xml.etree.ElementTree as ET
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

home = Path.home()
soap = "https://localhost:24381/MovieService"
mule = "https://localhost:24281/movies"
namespace = "urn:itmo:soa:movie:v1"
envelope = "http://schemas.xmlsoap.org/soap/envelope/"
is_mule = home == Path("/home/studs/s409909")
certs = home / ("mule/conf" if is_mule else "payara7/glassfish/domains/movie-soap/config")


def check(ok, message):
    if not ok:
        raise ValueError(message)


def send(url, method="GET", body=None, expected=200):
    through_mule = url.startswith(mule)
    cert = "mule.crt" if through_mule else "movie-soap.crt"
    context = ssl.create_default_context(cafile=certs / cert)
    headers = {"Content-Type": "application/json" if through_mule else "text/xml; charset=utf-8"}
    request = Request(url, body, headers, method=method)
    try:
        response = urlopen(request, context=context, timeout=15)
    except HTTPError as error:
        response = error
    with response:
        data = response.read()
        print(f"{method} {url} -> HTTP {response.status}")
        check(response.status == expected, data.decode(errors="replace")[:400])
        if through_mule:
            check(response.headers.get_content_type() == "application/json", "Ожидался JSON")
            return json.loads(data)
        return ET.fromstring(data)


def call(operation, fields, fault=False, show=False):
    xml = (f'<s:Envelope xmlns:s="{envelope}" xmlns:m="{namespace}">\n'
           f'  <s:Body><m:{operation}>{fields}</m:{operation}></s:Body>\n'
           '</s:Envelope>')
    if show:
        print(xml)
    root = send(soap, "POST", xml.encode(), 500 if fault else 200)
    if show:
        print(ET.tostring(root, encoding="unicode"))
    tag = f"{{{envelope}}}Fault" if fault else f"{{{namespace}}}{operation}Response"
    result = root.find(f"{{{envelope}}}Body/{tag}")
    check(result is not None, f"Нет ожидаемого ответа {tag}")
    return result


def test_soap():
    print("-- Movie SOAP / Payara --\n\n[1. Контракт WSDL]")
    wsdl = send(soap + "?wsdl")
    names = sorted(op.attrib["name"] for op in wsdl.findall(".//{*}portType/{*}operation"))
    print(f"Операций: {len(names)}")
    print(", ".join(names))
    check(set(names) == {"getMovies", "getMovieById", "createMovie", "updateMovie",
          "deleteMovie", "deleteMoviesByGenre", "getGenres", "getCountries",
          "getColors", "getMpaaRatings"}, "Неполный контракт WSDL")
    print("\n[2. Запрос и ответ SOAP 1.1]")
    genres = call("getGenres", "<search>dram</search>", show=True)
    check([item.text for item in genres.findall("item")] == ["DRAMA"], "Ошибка поиска жанра")
    print("\n[3. getMovies: фильтр DRAMA, размер страницы 1]")
    page = call("getMovies", "<filter>genre;eq;DRAMA</filter><size>1</size>").find("movies")
    check(page is not None and page.findtext("size") == "1", "Ошибка пагинации")
    print("Всего фильмов DRAMA:", page.findtext("totalElements"))
    if int(page.findtext("totalElements")):
        check(len(page.findall("items")) == 1 and page.findtext("items/genre") == "DRAMA", "Ошибка фильтра")
        print("Первый фильм:", page.findtext("items/name"))
    print("\n[4. getMovieById(0): ожидаемый SOAP Fault]")
    fault = call("getMovieById", "<id>0</id>", fault=True)
    kind = fault.findtext(".//type")
    print(f'{fault.findtext("faultstring")}: {kind}, поле {fault.findtext(".//field")}')
    check(kind == "INVALID_DATA" and fault.findtext(".//field") == "id", "Неверный SOAP Fault")


def test_mule():
    print("-- Oscar -> Mule ESB -> Movie SOAP --\n\n[1. GET /movies/genres -> getGenres]")
    genres = send(mule + "/genres")
    print(json.dumps(genres))
    direct = call("getGenres", "")
    check(genres["items"] == [x.text for x in direct.findall("item")], "Справочники различаются")
    print("\n[2. Создание временного фильма через SOAP]")
    name = "MuleTest-" + uuid.uuid4().hex[:12]
    created = call("createMovie", f"<movie><coordinates><x>1</x><y>2</y></coordinates>"
                   f"<genre>DRAMA</genre><mpaaRating>PG</mpaaRating><name>{name}</name>"
                   "<oscarsCount>1</oscarsCount></movie>")
    check(created.findtext("movie/name") == name, "Не подтверждено имя созданного фильма")
    mid = int(created.findtext("movie/id"))
    print(f"Создан {name}, id={mid}")
    try:
        print("\n[3. GET /movies -> getMovies]")
        page = send(f"{mule}?filter=id%3Beq%3B{mid}&sort=id%3Basc&page=0&size=1")
        check(page["totalElements"] == 1 and page["items"][0]["name"] == name, "Ошибка выборки")
        before = page["items"][0]["oscarsCount"]
        print(f"До изменения: oscarsCount={before}")
        print("\n[4. PATCH /movies/{id} -> updateMovie]")
        changed = send(f"{mule}/{mid}", "PATCH", b'{"oscarsCount":3}')
        after = call("getMovieById", f"<id>{mid}</id>").findtext("movie/oscarsCount")
        print(f"REST через Mule: {changed['oscarsCount']}, напрямую через SOAP: {after}")
        check(before == 1 and changed["id"] == mid and changed["oscarsCount"] == 3 and after == "3",
              "Изменение не подтверждено")
    finally:
        print("\n[5. Удаление временного фильма через SOAP]")
        call("deleteMovie", f"<id>{mid}</id>")
    missing = send(f"{mule}/{mid}", "PATCH", b'{"oscarsCount":2}', 404)
    print("Ожидаемый HTTP 404:", missing["message"])
    print("\n[6. Oscar -> Mule -> SOAP: проверка недопустимых жанров]")
    url = "https://localhost:24381/awards/oscar/genres/redistribute-rewards/THRILLER/INVALID"
    context = ssl.create_default_context(cafile=certs / "movie-soap.crt")
    try:
        with urlopen(Request(url, method="POST"), context=context, timeout=20):
            raise ValueError("Oscar принял недопустимые жанры")
    except HTTPError as error:
        check(error.code == 400, f"Oscar вернул HTTP {error.code}")
        errors = json.load(error)["errors"]
        check({e["field"] for e in errors} == {"from-genre", "to-genre"}, "Неожиданный ответ Oscar")
        print("Oscar HTTP 400:", errors[0]["message"])


try:
    if is_mule:
        test_mule()
    else:
        test_soap()
except (OSError, ValueError, TypeError, KeyError, IndexError, ET.ParseError) as error:
    sys.exit(f"ПРОВЕРКА НЕ ПРОЙДЕНА: {error}")
print("\nПРОЙДЕНО:", "три маршрута Mule и вызов Oscar" if is_mule else "WSDL, SOAP, фильтрация и SOAP Fault")
PY
