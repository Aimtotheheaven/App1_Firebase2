#include <WiFi.h>
#include <HTTPClient.h>
#include <WiFiClientSecure.h>

// 1. Red Wi-Fi de Wokwi
const char* ssid = "Wokwi-GUEST";
const char* password = "";

// 2. PEGA AQUÍ TU URL DE FIREBASE (SIN "/" al final)
// Ejemplo: "https://app1-firebase-default-rtdb.firebaseio.com"
const String firebaseHost = "https://appfirebase-bfdf7-default-rtdb.firebaseio.com";

// Pines Hardware
const int TRIG_PIN = 5;
const int ECHO_PIN = 18;
const int SERVO_PIN = 13;

// Control PWM nativo para el Servo (No requiere librerías extra)
const int PWM_FREQ = 50;
const int PWM_RES = 16;

String estadoTapaActual = "CERRADA";
unsigned long ultimoCiclo = 0;
const long intervaloMs = 2000;

void moverServo(int angulo) {
    // Convierte 0° - 180° a pulso PWM de 16 bits (500us a 2400us)
    int duty = map(angulo, 0, 180, 1638, 7864);
    ledcWrite(SERVO_PIN, duty);
}

void setup() {
    Serial.begin(115200);
    pinMode(TRIG_PIN, OUTPUT);
    pinMode(ECHO_PIN, INPUT);

    // Configurar PWM en pin 13
    ledcAttach(SERVO_PIN, PWM_FREQ, PWM_RES);
    moverServo(0); // Inicia CERRADA

    WiFi.begin(ssid, password, 6);
    Serial.print("Conectando a Wi-Fi");
    while (WiFi.status() != WL_CONNECTED) {
        delay(250);
        Serial.print(".");
    }
    Serial.println("\n[OK] Wi-Fi Conectado en Wokwi.");
}

void loop() {
    if (WiFi.status() != WL_CONNECTED) {
        Serial.println("[ALERTA] Reconectando Wi-Fi...");
        WiFi.begin(ssid, password, 6);
        delay(1000);
        return;
    }

    if (millis() - ultimoCiclo >= intervaloMs) {
        ultimoCiclo = millis();
        leerActuadorDesdeApp();
        float dist = leerSensorUltrasonico();
        enviarDistanciaAFirebase(dist);
    }
}

float leerSensorUltrasonico() {
    digitalWrite(TRIG_PIN, LOW);
    delayMicroseconds(2);
    digitalWrite(TRIG_PIN, HIGH);
    delayMicroseconds(10);
    digitalWrite(TRIG_PIN, LOW);

    long duracion = pulseIn(ECHO_PIN, HIGH, 30000);
    if (duracion == 0) return -1.0;
    return (duracion * 0.0343) / 2.0;
}

void leerActuadorDesdeApp() {
    WiFiClientSecure client;
    client.setInsecure();
    HTTPClient https;

    String url = firebaseHost + "/BasureroInteligente/estado_tapa.json";
    https.setFollowRedirects(HTTPC_STRICT_FOLLOW_REDIRECTS);

    if (https.begin(client, url)) {
        int httpCode = https.GET();
        if (httpCode == 200) {
            String payload = https.getString();
            payload.replace("\"", "");
            payload.trim();

            Serial.println("[APP -> ESP32] estado_tapa: " + payload);

            if (payload == "ABIERTA" && estadoTapaActual != "ABIERTA") {
                moverServo(90);
                estadoTapaActual = "ABIERTA";
                Serial.println(">>> SERVO GIRADO A 90° (TAPA ABIERTA) <<<");
            } else if (payload == "CERRADA" && estadoTapaActual != "CERRADA") {
                moverServo(0);
                estadoTapaActual = "CERRADA";
                Serial.println(">>> SERVO GIRADO A 0° (TAPA CERRADA) <<<");
            }
        } else {
            Serial.println("[ERROR GET] HTTP Code: " + String(httpCode));
        }
        https.end();
    }
}

void enviarDistanciaAFirebase(float distancia) {
    if (distancia < 0) return;

    WiFiClientSecure client;
    client.setInsecure();
    HTTPClient https;

    String url = firebaseHost + "/BasureroInteligente/distancia.json";
    https.setFollowRedirects(HTTPC_STRICT_FOLLOW_REDIRECTS);

    if (https.begin(client, url)) {
        https.addHeader("Content-Type", "application/json");
        int httpCode = https.PUT(String(distancia, 1));
        if (httpCode == 200) {
            Serial.println("[ESP32 -> APP] Distancia enviada: " + String(distancia, 1) + " cm");
        } else {
            Serial.println("[ERROR PUT] HTTP Code: " + String(httpCode));
        }
        https.end();
    }
}