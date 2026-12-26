package com.example

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import com.example.generated.memo.instructions.addMemoInstruction

/** Shows what an instruction built by the generated client holds. Nothing is signed or sent. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val instruction = addMemoInstruction(memo = "Hello Seeker")
        setContentView(TextView(this).apply {
            text = "Program: ${instruction.programId.base58()}\nData: ${instruction.data.decodeToString()}"
        })
    }
}
