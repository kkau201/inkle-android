package com.kaylakautai.inkle

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import androidx.fragment.app.FragmentActivity
import com.kaylakautai.inkle.common.ActivityProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks the Activity the user is in. [InkleApp] registers it with the Application, and Hilt
 * injects the same instance wherever an [ActivityProvider] is needed.
 */
@Singleton
class ReadingActivityLifecycleCallbacks @Inject constructor() :
    Application.ActivityLifecycleCallbacks, ActivityProvider {
    var currentActivity: Activity? = null

    override fun currentActivity(): Activity? = currentActivity

    override fun currentFragmentActivity(): FragmentActivity? = currentActivity as? FragmentActivity

    override fun onActivityPaused(activity: Activity) {
        Log.d("InkleLifecycle", "onActivityPaused: " + activity.javaClass.name)
        currentActivity = activity
    }

    override fun onActivityResumed(activity: Activity) {
        Log.d("InkleLifecycle", "onActivityResumed: " + activity.javaClass.name)
        currentActivity = activity
    }

    override fun onActivityStarted(activity: Activity) {
        Log.d("InkleLifecycle", "onActivityStarted: " + activity.javaClass.name)
        currentActivity = activity
    }

    override fun onActivityDestroyed(activity: Activity) {
        Log.d("InkleLifecycle", "onActivityDestroyed: " + activity.javaClass.name)
        // Don't hold on to a destroyed Activity (avoids leaking it across rotation etc.)
        if (currentActivity === activity) currentActivity = null
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {
        Log.d("InkleLifecycle", "onActivitySaveInstanceState: " + activity.javaClass.name)
    }

    override fun onActivityStopped(activity: Activity) {
        Log.d("InkleLifecycle", "onActivityStopped: " + activity.javaClass.name)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        Log.d("InkleLifecycle", "onActivityCreated: " + activity.javaClass.name)
        currentActivity = activity
    }
}