# Публикация «Лавки» вручную

## Репозиторий

1. Войдите в свой аккаунт и откройте [создание репозитория](https://github.com/new). Укажите Lavka, выберите Public. Оставьте репозиторий пустым, без автоматического README, лицензии и .gitignore. Эти файлы проекта, кроме лицензии, уже есть локально.
2. Откройте терминал в корне проекта. Проверьте историю и список файлов.

```powershell
git status
git log --oneline
git ls-files
```

Если Git сообщает о другом владельце папки (dubious ownership), сначала убедитесь, что это ваш каталог проекта. Только для него можно выполнить `git config --global --add safe.directory "D:/уцуфк/нейро/софияозон"`. Если команда git не найдена, используйте терминал с установленным Git for Windows.

3. Для будущих коммитов укажите свои имя и адрес из настроек GitHub. Подставьте свои значения. Первые локальные коммиты сделаны с техническим автором Lavka.

```powershell
git config user.name "ВАШЕ ИМЯ"
git config user.email "ВАШ EMAIL"
```

4. В README уже есть три изображения экранов из Robolectric. При желании замените их снимками телефона с тестовыми данными в doc/screenshots. В этом случае выполните `git add doc/screenshots` и `git commit -m "Заменить изображения снимками с телефона"`.
5. Скопируйте HTTPS-адрес созданного репозитория, замените адрес в следующем примере и выполните команды по очереди.

```powershell
git remote add origin https://github.com/ВАШ_ЛОГИН/Lavka.git
git push -u origin main
```

Если origin уже существует, проверьте его командой `git remote -v`. Не отправляйте проект, пока не убедитесь, что адрес правильный. При запросе авторизации войдите через браузер. [Справка GitHub о публикации локального кода](https://docs.github.com/en/migrations/importing-source-code/using-the-command-line-to-import-source-code/adding-locally-hosted-code-to-github).

## Доска

В разделе Projects создайте проект с представлением Board. Настройте поле Status с четырьмя вариантами Backlog, In Progress, Review, Done. Проверьте доступ преподавателя к доске отдельно от репозитория. [Руководство GitHub Projects](https://docs.github.com/en/issues/planning-and-tracking-with-projects/creating-projects/creating-a-project).

Для карточек используйте реальные задачи из [плана](plan.md). В Done можно поместить проектирование БД, управление каталогом и оформление заказа. В Review — проверку версии 0.7 на телефоне. В In Progress — оформление репозитория. В Backlog — подготовку к защите. Обновляйте статусы по факту выполнения.

## APK

После проверки на телефоне откройте Releases в репозитории, создайте релиз с тегом v0.7 для ветки main и прикрепите Lavka-0.7.apk из папки build. Проверьте, что APK скачивается из опубликованного релиза. [Инструкция GitHub Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository).

История проекта в Git начинается с версии 0.6. В ней нет отдельных коммитов за ранние этапы. Сохраните эту историю и фиксируйте дальнейшие изменения по мере работы.
