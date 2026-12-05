# Play policy review

- Inspect the packaged Play manifest. It must omit AccessibilityService and the Power device actuator, and list only permissions supported by user-facing features.
- Review the stated use of the special-use foreground service. Provide a demonstration of user-started progress, notification Stop and the brief lifetime of the service. Explain notification-listener access before sending the user to Android settings.
- Review the media, Android assistant, and Termux entry points. The project preview has no JavaScript execution, and Termux offers only fixed user-triggered templates.
- The current Play requirement for new mobile apps and updates is API 36. Agnoton targets API 36. Recheck at submission, run the Play pre-launch report and review Play App Signing, Accessibility, content rating, Data safety and third-party library disclosure. [Play target API requirements](https://developer.android.com/google/play/requirements/target-sdk)
- Provide the Privacy Policy URL, a monitored publisher contact, reviewer access and completed physical and beta evidence before launch. Submission and Play review are pending.
