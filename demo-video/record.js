const fs = require("fs");
const path = require("path");
const { chromium } = require("playwright");

const BASE = "http://localhost:3001";
const ROOT = path.resolve(__dirname, "..");
const SCALE = Number(process.env.SCALE || "1");
const SMOKE = process.env.MODE === "smoke";
const SCREEN = process.env.SCREEN === "1";
const VIDEO_DIR = path.join(__dirname, "raw");

function readEnv(file, key) {
  const text = fs.readFileSync(file, "utf8");
  for (const line of text.split(/\r?\n/)) {
    const match = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (!match || match[1] !== key) continue;
    let value = match[2].trim();
    if ((value.startsWith('"') && value.endsWith('"')) || (value.startsWith("'") && value.endsWith("'"))) {
      value = value.slice(1, -1);
    }
    return value;
  }
  throw new Error("В окружении нет " + key);
}

const ADMIN_EMAIL = readEnv(path.join(ROOT, ".env"), "ADMIN_EMAIL");
const ADMIN_PASSWORD = readEnv(path.join(ROOT, ".env"), "ADMIN_PASSWORD");
const ANALYST_EMAIL = readEnv("D:\\4 курс\\library\\library_228\\server\\.env", "POTOK_ANALYST_EMAIL");
const ANALYST_PASSWORD = readEnv("D:\\4 курс\\library\\library_228\\server\\.env", "POTOK_ANALYST_PASSWORD");
const OBSERVER_EMAIL = "observer.demo.potok@example.com";
const OBSERVER_PASSWORD = "Observe-demo-1";

const VIEW_W = 1380;
const VIEW_H = 740;
const dwell = (page, ms) => page.waitForTimeout(Math.round(ms * SCALE));

function log(step) {
  console.log("STEP " + step);
}

async function moveClick(page, locator) {
  await locator.scrollIntoViewIfNeeded();
  const box = await locator.boundingBox();
  if (box) {
    await page.mouse.move(box.x + Math.min(box.width / 2, 180), box.y + Math.min(box.height / 2, 18), { steps: 16 });
    await dwell(page, 280);
  }
  await locator.click();
}

async function typeInto(page, locator, text) {
  await moveClick(page, locator);
  await locator.fill("");
  await locator.pressSequentially(text, { delay: 32 });
}

async function reset(page) {
  await page.goto(BASE + "/login", { waitUntil: "domcontentloaded" });
  await page.evaluate(() => localStorage.clear());
  await page.goto(BASE + "/login", { waitUntil: "domcontentloaded" });
  await page.getByRole("heading", { name: "Вход" }).waitFor();
}

async function login(page, email, password) {
  await reset(page);
  await dwell(page, 700);
  await typeInto(page, page.getByLabel("Электронная почта"), email);
  await typeInto(page, page.getByLabel("Пароль"), password);
  await moveClick(page, page.getByRole("button", { name: "Войти", exact: true }));
  await page.getByRole("heading", { name: "Обзор" }).waitFor({ timeout: 20000 });
  await dwell(page, 1200);
}

async function logout(page) {
  await moveClick(page, page.getByRole("button", { name: "Выйти" }));
  await page.getByRole("heading", { name: "Вход" }).waitFor();
  await dwell(page, 800);
}

async function openNav(page, name) {
  await moveClick(page, page.getByRole("link", { name }));
  await dwell(page, 1400);
}

async function scrollPage(page, times, delta) {
  const size = page.viewportSize() || { width: VIEW_W, height: VIEW_H };
  await page.mouse.move(size.width / 2, size.height / 2, { steps: 10 });
  for (let index = 0; index < times; index += 1) {
    await page.mouse.wheel(0, delta);
    await dwell(page, 700);
  }
}

async function restoreGenerator() {
  const response = await fetch(BASE + "/api/auth/login", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email: ADMIN_EMAIL, password: ADMIN_PASSWORD }),
  });
  if (!response.ok) return;
  const data = await response.json();
  await fetch(BASE + "/api/settings/generator", {
    method: "PUT",
    headers: { "Content-Type": "application/json", Authorization: "Bearer " + data.accessToken },
    body: JSON.stringify({ enabled: false, intensity: "HIGH", scenario: "ERROR_BURST" }),
  });
}

async function smoke(page) {
  await login(page, ADMIN_EMAIL, ADMIN_PASSWORD);
  for (const name of ["Мониторинг", "Отклонения", "Процессы", "Источники", "Настройки анализа"]) {
    await openNav(page, name);
  }
  await page.goto(BASE + "/swagger-ui/index.html", { waitUntil: "domcontentloaded" });
  await page.getByText("Визуальная аналитика отклонений").first().waitFor({ timeout: 20000 });
  await page.goto(BASE + "/api/health", { waitUntil: "domcontentloaded" });
  log("SMOKE_OK");
}

async function showAuth(page) {
  log("auth");
  await reset(page);
  await dwell(page, 2200);
  await moveClick(page, page.getByRole("button", { name: "Войти", exact: true }));
  await dwell(page, 1800);
  await typeInto(page, page.getByLabel("Электронная почта"), "not-an-email");
  await typeInto(page, page.getByLabel("Пароль"), "Wrong-pass-1");
  await moveClick(page, page.getByRole("button", { name: "Войти", exact: true }));
  await dwell(page, 1800);
  await typeInto(page, page.getByLabel("Электронная почта"), "nobody@example.com");
  await typeInto(page, page.getByLabel("Пароль"), "Wrong-pass-1");
  await moveClick(page, page.getByRole("button", { name: "Войти", exact: true }));
  await page.getByRole("alert").waitFor();
  await dwell(page, 2200);

  await moveClick(page, page.getByRole("button", { name: "Нет учётной записи? Зарегистрироваться" }));
  await page.getByRole("heading", { name: "Регистрация" }).waitFor();
  await dwell(page, 900);
  await typeInto(page, page.getByLabel("Имя"), "Ольга");
  await typeInto(page, page.getByLabel("Фамилия"), "Наблюдатель");
  await typeInto(page, page.getByLabel("Электронная почта"), OBSERVER_EMAIL);
  await typeInto(page, page.getByLabel("Пароль"), "short");
  await moveClick(page, page.getByRole("button", { name: "Создать учётную запись" }));
  await dwell(page, 1600);
  await typeInto(page, page.getByLabel("Пароль"), OBSERVER_PASSWORD);
  await moveClick(page, page.getByRole("button", { name: "Создать учётную запись" }));
  const registered = await page.getByRole("heading", { name: "Обзор" }).waitFor({ timeout: 12000 }).then(() => true).catch(() => false);
  if (!registered) {
    await moveClick(page, page.getByRole("button", { name: "Уже есть учётная запись? Войти" }));
    await login(page, OBSERVER_EMAIL, OBSERVER_PASSWORD);
  }
  await dwell(page, 1800);
  await page.getByText("Наблюдатель").first().waitFor();
  await dwell(page, 1200);
  await page.goto(BASE + "/settings", { waitUntil: "domcontentloaded" });
  await page.getByRole("heading", { name: "Обзор" }).waitFor();
  await dwell(page, 1400);
  await page.goto(BASE + "/admin", { waitUntil: "domcontentloaded" });
  await page.getByRole("heading", { name: "Обзор" }).waitFor();
  await dwell(page, 1400);
  await openNav(page, "Процессы");
  await dwell(page, 1200);
  await logout(page);

  log("analyst");
  await login(page, ANALYST_EMAIL, ANALYST_PASSWORD);
  await page.getByRole("link", { name: "Настройки анализа" }).waitFor();
  await dwell(page, 1000);
  await page.goto(BASE + "/admin", { waitUntil: "domcontentloaded" });
  await page.getByRole("heading", { name: "Обзор" }).waitFor();
  await dwell(page, 1200);
  await openNav(page, "Процессы");
  await dwell(page, 1000);
  await logout(page);

  log("admin");
  await login(page, ADMIN_EMAIL, ADMIN_PASSWORD);
  await page.getByRole("link", { name: "Настройки анализа" }).waitFor();
  await dwell(page, 1600);
}

async function showDashboard(page) {
  log("dashboard");
  await openNav(page, "Обзор");
  await dwell(page, 2500);
  await scrollPage(page, 4, 520);
  await dwell(page, 1800);
  await scrollPage(page, 3, -700);
  for (const label of ["1 час", "6 часов", "7 дней"]) {
    await moveClick(page, page.getByRole("button", { name: label, exact: true }));
    await dwell(page, label === "7 дней" ? 7000 : 2200);
  }
  const process = page.getByLabel("Бизнес-процесс");
  for (const name of ["Обработка заказов", "Складские операции", "Библиотечное обращение", "Все процессы обзора"]) {
    await process.selectOption({ label: name });
    await dwell(page, 2200);
  }
  await scrollPage(page, 4, 560);
  await dwell(page, 6000);
}

async function showMonitoring(page) {
  log("monitoring");
  await openNav(page, "Мониторинг");
  await moveClick(page, page.getByRole("button", { name: "7 дней", exact: true }));
  await dwell(page, 1800);
  await page.getByLabel("Фильтр процесса").selectOption({ label: "Обработка заказов" });
  await dwell(page, 1600);
  await page.getByLabel("Фильтр показателя").selectOption({ label: "Время обработки заказа" });
  await dwell(page, 1600);
  await page.getByLabel("Фильтр статуса").selectOption({ label: "Проанализировано" });
  await dwell(page, 5000);
  await moveClick(page, page.locator("th").getByRole("button", { name: /Значение/ }));
  await dwell(page, 1600);
  await moveClick(page, page.locator("th").getByRole("button", { name: /Время/ }));
  await dwell(page, 1400);
  const next = page.getByRole("button", { name: "Дальше" });
  if (await next.isEnabled()) {
    await moveClick(page, next);
    await dwell(page, 1600);
  }
  await page.getByLabel("Фильтр процесса").selectOption({ label: "Все процессы" });
  await page.getByLabel("Фильтр показателя").selectOption({ label: "Все показатели" });
  await page.getByLabel("Фильтр статуса").selectOption({ label: "Все статусы" });
  await dwell(page, 1400);
}

async function showAnomalyAndMetric(page) {
  log("anomaly");
  await logout(page);
  await login(page, ANALYST_EMAIL, ANALYST_PASSWORD);
  await openNav(page, "Отклонения");
  await page.getByLabel("Период отклонений").selectOption({ label: "7 дней" });
  await dwell(page, 1500);
  await page.getByLabel("Серьёзность").selectOption({ label: "Критическая" });
  await dwell(page, 1400);
  await page.getByLabel("Серьёзность").selectOption({ label: "Любая серьёзность" });
  await page.getByLabel("Процесс отклонения").selectOption({ label: "Складские операции" });
  await dwell(page, 1600);
  await moveClick(page, page.getByRole("button", { name: /Сортировка/ }));
  await dwell(page, 1400);
  const preferred = page.getByRole("link", { name: "Расхождения остатков" });
  if (await preferred.count()) await moveClick(page, preferred.first());
  else await moveClick(page, page.locator("tbody a").first());
  await page.getByRole("heading", { name: "Отклонение" }).waitFor();
  await dwell(page, 8000);
  await scrollPage(page, 2, 420);
  await typeInto(page, page.locator("textarea"), "Проверено на демонстрации: значение выбивается из соседнего окна.");
  await moveClick(page, page.getByRole("button", { name: "На рассмотрении" }));
  await page.getByText("На рассмотрении").first().waitFor();
  await dwell(page, 2200);
  const metricLink = page.locator("p.lede a");
  await moveClick(page, metricLink);
  await page.getByRole("heading", { level: 2 }).waitFor();
  await dwell(page, 1800);
  await moveClick(page, page.getByRole("button", { name: "7 дней", exact: true }));
  await dwell(page, 5500);
  await page.getByLabel("Шаг агрегации").selectOption({ label: "1 час" });
  await dwell(page, 1800);
  await page.getByLabel("Шаг агрегации").selectOption({ label: "5 минут" });
  await dwell(page, 1600);
  await scrollPage(page, 2, 480);
  await moveClick(page, page.getByRole("button", { name: "Запустить анализ" }));
  await page.getByText(/Анализ поставлен в очередь/).waitFor({ timeout: 20000 });
  await dwell(page, 7000);
  await logout(page);
  await login(page, ADMIN_EMAIL, ADMIN_PASSWORD);
}

async function showProcesses(page) {
  log("processes");
  await openNav(page, "Процессы");
  await dwell(page, 1800);
  await scrollPage(page, 2, 420);
  const library = [
    "Число бронирований",
    "Число одобрений",
    "Число возвратов",
    "Число отмен",
    "Число отзывов",
  ];
  for (const name of library) {
    await openNav(page, "Процессы");
    const link = page.getByRole("link", { name, exact: true });
    await moveClick(page, link);
    await page.getByRole("heading", { name, exact: true }).waitFor();
    await moveClick(page, page.getByRole("button", { name: "7 дней", exact: true }));
    await dwell(page, 4500);
  }
  await openNav(page, "Процессы");
  await moveClick(page, page.getByRole("link", { name: "Время обработки заказа", exact: true }));
  await page.getByRole("heading", { name: "Время обработки заказа" }).waitFor();
  await moveClick(page, page.getByRole("button", { name: "7 дней", exact: true }));
  await dwell(page, 2200);
  await scrollPage(page, 2, 400);
  await openNav(page, "Процессы");
  await moveClick(page, page.getByRole("link", { name: "Время отбора", exact: true }));
  await dwell(page, 1800);

  await openNav(page, "Процессы");
  await scrollPage(page, 3, 500);
  const form = page.locator("form").filter({ hasText: "Новый процесс" });
  await moveClick(page, form.getByRole("button", { name: "Добавить" }));
  await dwell(page, 1400);
  const code = form.getByLabel("Код");
  const already = await page.getByRole("heading", { name: "Учебный процесс" }).count();
  await typeInto(page, code, "lecture-demo");
  await typeInto(page, form.getByLabel("Название"), "Учебный процесс");
  await typeInto(page, form.getByLabel("Описание"), "Процесс создан во время демонстрации, чтобы показать добавление.");
  await moveClick(page, form.getByRole("button", { name: "Добавить" }));
  if (already) await page.getByText("Процесс с таким кодом уже существует").waitFor({ timeout: 10000 });
  else await page.getByRole("heading", { name: "Учебный процесс" }).waitFor({ timeout: 10000 });
  await dwell(page, 1800);
}

async function showSources(page) {
  log("sources");
  await openNav(page, "Источники");
  await dwell(page, 1600);
  await scrollPage(page, 2, 420);
  await dwell(page, 1600);
  const test = page.locator("form").filter({ hasText: "Тестовая отправка" });
  await test.getByLabel("Источник").selectOption({ label: "API приёма событий" });
  await test.locator("select").nth(1).selectOption({ label: "Обработка заказов: Время обработки заказа" });
  await dwell(page, 800);
  await moveClick(page, test.getByRole("button", { name: "Отправить событие" }));
  await page.getByText(/Событие принято/).waitFor({ timeout: 15000 });
  await dwell(page, 2000);

  const create = page.locator("form").filter({ hasText: "Новый источник" });
  await scrollPage(page, 2, 500);
  const sourceExists = await page.getByRole("heading", { name: "Учебный источник" }).count();
  await typeInto(page, create.getByLabel("Код"), "lecture-manual");
  await typeInto(page, create.getByLabel("Название"), "Учебный источник");
  await create.getByLabel("Тип").selectOption({ label: "Ручной ввод" });
  await typeInto(page, create.getByLabel("Описание"), "Источник создан во время демонстрации.");
  await moveClick(page, create.getByRole("button", { name: "Добавить" }));
  if (sourceExists) await page.getByText("Источник с таким кодом уже существует").waitFor({ timeout: 10000 });
  else await page.getByRole("heading", { name: "Учебный источник" }).waitFor({ timeout: 10000 });
  await dwell(page, 1800);
}

async function showGenerator(page) {
  log("generator");
  await openNav(page, "Настройки анализа");
  await dwell(page, 1200);
  const method = page.getByLabel("Метод");
  await method.selectOption({ label: "Isolation Forest" });
  await dwell(page, 1400);
  await method.selectOption({ label: "Медиана и MAD" });
  await dwell(page, 900);
  await method.selectOption({ label: "Автоматический набор" });
  await dwell(page, 900);
  await page.getByLabel("Включить поток").check();
  await page.getByLabel("Интенсивность").selectOption({ label: "Средняя" });
  await page.getByLabel("Сценарий").selectOption({ label: "Резкий рост времени обработки" });
  await moveClick(page, page.getByRole("button", { name: "Сохранить генератор" }));
  await page.getByText("Генератор включён").waitFor();
  await dwell(page, 1200);
  await openNav(page, "Мониторинг");
  await moveClick(page, page.getByRole("button", { name: "1 час", exact: true }));
  await dwell(page, 14000);
  await scrollPage(page, 1, 240);
  await openNav(page, "Настройки анализа");
  await page.getByLabel("Включить поток").uncheck();
  await page.getByLabel("Интенсивность").selectOption({ label: "Высокая" });
  await page.getByLabel("Сценарий").selectOption({ label: "Всплеск ошибок" });
  await moveClick(page, page.getByRole("button", { name: "Сохранить генератор" }));
  await page.getByText("Генератор выключен").waitFor();
  await dwell(page, 1600);
}

async function showTechnical(page) {
  log("technical");
  await page.goto(BASE + "/swagger-ui/index.html", { waitUntil: "domcontentloaded" });
  await page.getByText("Визуальная аналитика отклонений").first().waitFor({ timeout: 20000 });
  await dwell(page, 5000);
  await scrollPage(page, 4, 640);
  await dwell(page, 5000);
  await page.goto(BASE + "/api/health", { waitUntil: "domcontentloaded" });
  await dwell(page, 2500);
  await page.goto(BASE + "/", { waitUntil: "domcontentloaded" });
  await page.getByRole("heading", { name: "Обзор" }).waitFor();
  await dwell(page, 1800);
}

async function main() {
  fs.mkdirSync(VIDEO_DIR, { recursive: true });
  const browser = await chromium.launch({
    headless: false,
    slowMo: SMOKE ? 0 : 45,
    args: ["--window-position=0,0", "--force-device-scale-factor=1", ...(SCREEN ? ["--start-maximized"] : [])],
  });
  const context = await browser.newContext({
    viewport: SCREEN ? null : { width: VIEW_W, height: VIEW_H },
    ...(SCREEN ? {} : { deviceScaleFactor: 1 }),
    locale: "ru-RU",
    recordVideo: SMOKE || SCREEN ? undefined : { dir: VIDEO_DIR, size: { width: VIEW_W, height: VIEW_H } },
  });
  await context.addInitScript(() => {
    const paint = () => {
      if (document.getElementById("demo-cursor")) return;
      const dot = document.createElement("div");
      dot.id = "demo-cursor";
      dot.style.cssText = "position:fixed;z-index:2147483647;width:18px;height:18px;border-radius:50%;background:#ff2d55;border:2px solid #fff;pointer-events:none;transform:translate(-50%,-50%);left:40px;top:40px;box-shadow:0 0 0 4px rgba(255,45,85,.25)";
      document.body.appendChild(dot);
      document.addEventListener("mousemove", (event) => {
        dot.style.left = event.clientX + "px";
        dot.style.top = event.clientY + "px";
      }, true);
    };
    if (document.body) paint();
    else document.addEventListener("DOMContentLoaded", paint);
  });
  const page = await context.newPage();
  const session = await context.newCDPSession(page);
  const { windowId } = await session.send("Browser.getWindowForTarget");
  await session.send("Browser.setWindowBounds", {
    windowId,
    bounds: SCREEN
      ? { windowState: "maximized" }
      : { left: 0, top: 0, width: VIEW_W, height: VIEW_H, windowState: "normal" },
  });
  if (SCREEN) {
    await page.goto(BASE + "/login", { waitUntil: "domcontentloaded" });
    await page.getByRole("heading", { name: "Вход" }).waitFor();
    await page.waitForTimeout(8000);
  }
  try {
    if (SMOKE) await smoke(page);
    else {
      await showAuth(page);
      await showDashboard(page);
      await showMonitoring(page);
      await showAnomalyAndMetric(page);
      await showProcesses(page);
      await showSources(page);
      await showGenerator(page);
      await showTechnical(page);
      log("DEMO_OK");
    }
  } catch (error) {
    console.error("DEMO_FAIL " + error.message);
    try {
      await page.screenshot({ path: path.join(__dirname, "failure.png"), fullPage: false });
    } catch (shotError) {
      console.error("shot " + shotError.message);
    }
    throw error;
  } finally {
    await context.close();
    await browser.close();
    await restoreGenerator();
  }
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
