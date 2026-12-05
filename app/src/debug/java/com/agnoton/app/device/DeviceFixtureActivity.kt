package com.agnoton.app.device

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.agnoton.app.R

class DeviceFixtureActivity : Activity() {
    private lateinit var keyboardField: EditText
    private lateinit var gesture: View
    private lateinit var proof: TextView
    private var visualChanged = false
    internal var gestures = 0
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reset()
    }

    @SuppressLint("ClickableViewAccessibility")
    internal fun reset(
        protected: Boolean = false,
        visual: Boolean = false,
    ) {
        val content =
            LinearLayout(this).apply {
                id = R.id.agnoton_test_screen
                orientation = LinearLayout.VERTICAL
                isFocusableInTouchMode = true
            }
        setContentView(content)
        visualChanged = false
        gestures = 0
        proof =
            TextView(this).apply {
                id = R.id.fixture_ready
                setText(R.string.fixture_ready_label)
            }
        val toggle = {
            proof.id = R.id.fixture_done
            proof.setText(R.string.fixture_changed_label)
        }
        keyboardField =
            EditText(this).apply {
                id = if (protected) R.id.fixture_password else R.id.fixture_input
                if (protected) {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    setText(PRIVATE_MARKER)
                }
                setHint(R.string.fixture_input_hint)
            }
        gesture =
            View(this).apply {
                if (!visual) id = R.id.fixture_gesture
                importantForAccessibility = if (visual) View.IMPORTANT_FOR_ACCESSIBILITY_NO else View.IMPORTANT_FOR_ACCESSIBILITY_YES
                setBackgroundColor(Color.BLUE)
                setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        gestures++
                        visualChanged = true
                        setBackgroundColor(Color.YELLOW)
                        toggle()
                    }
                    true
                }
                isClickable = false
            }
        if (!visual) {
            content.addView(action(R.id.fixture_primary, R.string.fixture_primary_label, toggle))
            content.addView(action(R.id.fixture_secondary, R.string.fixture_secondary_label, toggle))
            content.addView(keyboardField)
        }
        content.addView(gesture, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        content.addView(proof)
        content.requestFocus()
    }

    internal fun didShowProof() = proof.id == R.id.fixture_done

    internal fun matchesInput(expected: String) = keyboardField.text.toString() == expected

    internal fun didChangePixels() = visualChanged

    private fun action(
        resource: Int,
        title: Int,
        onClick: () -> Unit,
    ) = Button(this).apply {
        id = resource
            setText(title)
        setOnClickListener { onClick() }
    }
}

internal const val PRIVATE_MARKER = "DeviceFixtureSecretCannotAppear6428571"
