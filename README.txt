Bamboo Farm (client-side, Minecraft 26.3, Fabric)

BUILD
  1) ติดตั้ง JDK 25
  2) ในโฟลเดอร์นี้รัน:  gradle wrapper --gradle-version 9.6.0     (ครั้งเดียว ถ้ายังไม่มี gradlew)
     แล้วรัน:           ./gradlew build        (Windows: gradlew.bat build)
     หรือเปิดโฟลเดอร์นี้ด้วย IntelliJ IDEA แล้วให้มันนำเข้า Gradle เอง
  3) ได้ไฟล์ build/libs/bamboofarm-1.0.0.jar  (อย่าใช้ไฟล์ -sources)

INSTALL
  ใส่ jar + Fabric API (0.164.0+26.3 หรือใหม่กว่า) ลงใน mods ของเครื่องตัวเอง
  เซิร์ฟเวอร์ไม่ต้องลงอะไร

USE
  ยืนที่มุมแรก /set a   ยืนที่มุมตรงข้าม /set b   ถือไผ่ใน hotbar   /plant start   (/plant stop)

BUILD แบบไม่ต้องลงอะไรในเครื่อง (GitHub Actions)
  1) สร้าง repo ใหม่บน github.com แล้วอัปโหลดไฟล์ทั้งหมดในโฟลเดอร์นี้ (รวมโฟลเดอร์ .github)
  2) แท็บ Actions -> รอ workflow "build" ขึ้นเขียว -> เปิดรันนั้น -> ดาวน์โหลด "bamboofarm-jar" ในส่วน Artifacts
  3) แตกซิป จะได้ bamboofarm-1.0.0.jar ใส่ในโฟลเดอร์ mods ได้เลย
