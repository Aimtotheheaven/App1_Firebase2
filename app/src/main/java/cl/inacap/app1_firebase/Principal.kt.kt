package cl.inacap.app1_firebase

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.security.MessageDigest

class Principal : AppCompatActivity() {

    private lateinit var txtusu: EditText
    private lateinit var txtcon: EditText
    private lateinit var btnini: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_principal)

        txtusu = findViewById(R.id.txtusu)
        txtcon = findViewById(R.id.txtcon)
        btnini = findViewById(R.id.btnini)

        validarUsuarioPorDefecto()
        botonLogin()
        desactivarFlecha()
    }

    private fun validarUsuarioPorDefecto() {
        val userRef = FirebaseDatabase.getInstance().getReference("Usuarios/usuario_default")
        userRef.get().addOnSuccessListener { snapshot ->
            if (snapshot.exists()) {
                val nombreOp = snapshot.child("nombre").getValue(String::class.java) ?: "Thomas Guerra"
                val rolOp = snapshot.child("rol").getValue(String::class.java) ?: "Operador Hospitalario"
                val activo = snapshot.child("activo").getValue(Boolean::class.java) ?: false
                val hashSesion = sha256("$nombreOp|$rolOp|$activo")

                if (activo) {
                    Log.d("AUTH_IOT", "Usuario por defecto activo: $nombreOp ($rolOp) | SHA-256: $hashSesion")
                }
            }
        }.addOnFailureListener { error ->
            Log.e("AUTH_IOT", "Error al verificar usuario por defecto: ${error.message}")
        }
    }

    fun botonLogin() {
        btnini.setOnClickListener {
            val usuText = txtusu.text.toString().trim()
            val conText = txtcon.text.toString().trim()

            if (usuText.isEmpty() || conText.isEmpty()) {
                Toast.makeText(this@Principal, "¡ Complete Los Campos Faltantes !", Toast.LENGTH_LONG).show()
            } else {
                val nom = usuText.uppercase()
                val conHash = sha256(conText)
                val conNum = conText.toIntOrNull() ?: 0
                var estado = false

                val dbref = FirebaseDatabase.getInstance().getReference("Usuario")

                dbref.addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        for (x in snapshot.children) {
                            val dbNombre = x.child("nombre").value?.toString() ?: ""
                            val dbConRaw = x.child("contraseña").value?.toString() ?: ""

                            // Valida contra hash SHA-256 (ISO 27001) o valor legado si aún no se actualiza
                            val passwordValida = (conHash == dbConRaw) || (conText == dbConRaw)

                            if (nom.equals(dbNombre, ignoreCase = true) && passwordValida) {
                                estado = true
                                val ema = x.child("email").value?.toString() ?: ""
                                val tip = x.child("tipo").value?.toString() ?: ""

                                val usu = Usuario(nom, ema, tip, conNum)
                                val intent = Intent(this@Principal, Menu::class.java)
                                intent.putExtra("usu", usu)
                                startActivity(intent)
                                break
                            }
                        }

                        if (!estado) {
                            txtusu.setText("")
                            txtcon.setText("")
                            Toast.makeText(this@Principal, "¡ Error de Usuario y/o Contraseña !", Toast.LENGTH_SHORT).show()
                        }
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Toast.makeText(this@Principal, "Error en la base de datos", Toast.LENGTH_SHORT).show()
                    }
                })
            }
        }
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun desactivarFlecha() {
        onBackPressedDispatcher.addCallback(this) {}
    }
}