# Линия — сервер 1.0.0

Python 3.12, стандартная библиотека, SQLite. Отдельный репозиторий Render.

1. Загрузить содержимое этого архива в новый GitHub-репозиторий.
2. Render → New → Blueprint → выбрать репозиторий; проверить стоимость платного starter и диска перед подтверждением.
3. После запуска открыть https://ВАШ-АДРЕС.onrender.com/health. Ответ: {"ok":true,"version":"1.0"}.
4. Установить этот HTTPS-адрес в переменную GitHub Actions LINIYA_API_URL мобильного репозитория.
5. Для звонков между разными сетями настроить собственный TURN и ICE_SERVERS (JSON-массив с urls, username, credential).

Ручная настройка:
- Build: `python -m py_compile app.py`
- Start: `python app.py`
- Health check: /health
- Persistent disk: /var/data
- DATABASE_PATH=/var/data/liniya.sqlite3

Локально: `python app.py` (PORT=8000 по умолчанию). Тесты: `python test_api.py`.
Сервер прототипа работает в одной инстанции. He требует сторонних Python-пакетов. HTTPS предоставляется Render. Тестовые пароли и токены не включены. Следует добавить ограничение запросов, резервное копирование, E2EE чатов и полноценный security audit перед общедоступным релизом.
